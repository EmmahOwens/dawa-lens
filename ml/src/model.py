"""MobileNetV3-Small + 2-Layer BiLSTM + CTC network for edge prescription HTR.

Tensor flow for input (B, 1, 64, 256):
  1. 1-channel adapted MobileNetV3-Small stem (pretrained RGB weights averaged across channels)
  2. Asymmetric stride modification on final two stride-2 blocks: (2, 2) -> (2, 1)
     preserving horizontal sequence resolution T = 32 across width 256
  3. Height collapse via mean(dim=2) -> (B, 32, 576) (clean ONNX opset 17 export)
  4. 2-layer Bidirectional LSTM (256 units/direction, dropout 0.2) -> (B, 32, 512)
  5. Linear transcription head -> (B, 32, num_classes) raw logits for CTC loss
"""
from __future__ import annotations

import torch
import torch.nn as nn
from torchvision.models import MobileNet_V3_Small_Weights, mobilenet_v3_small


def _replace_first_conv_to_grayscale(backbone: nn.Module) -> None:
    """Convert the 3-channel input Conv2d of MobileNetV3-Small to 1-channel grayscale."""
    first_conv: nn.Conv2d = backbone.features[0][0]
    new_conv = nn.Conv2d(
        in_channels=1,
        out_channels=first_conv.out_channels,
        kernel_size=first_conv.kernel_size,
        stride=first_conv.stride,
        padding=first_conv.padding,
        bias=first_conv.bias is not None,
    )
    with torch.no_grad():
        new_conv.weight.copy_(first_conv.weight.mean(dim=1, keepdim=True))
        if first_conv.bias is not None:
            new_conv.bias.copy_(first_conv.bias)
    backbone.features[0][0] = new_conv


def _apply_asymmetric_strides(backbone: nn.Module, keep_horizontal_after: int = 3) -> None:
    """Convert later (2, 2) downsampling strides to (2, 1) so width stays W/8 (T=32 for W=256)."""
    stride2_seen = 0
    for module in backbone.features.modules():
        if isinstance(module, nn.Conv2d) and module.stride == (2, 2):
            stride2_seen += 1
            if stride2_seen > keep_horizontal_after:
                module.stride = (2, 1)


class MobileNetV3BiLSTMCTC(nn.Module):
    """Lightweight CRNN designed for INT8 ONNX edge execution on Android CPUs."""

    def __init__(
        self,
        num_classes: int,
        rnn_hidden: int = 256,
        rnn_layers: int = 2,
        rnn_dropout: float = 0.2,
        pretrained: bool = True,
    ) -> None:
        super().__init__()
        weights = MobileNet_V3_Small_Weights.DEFAULT if pretrained else None
        backbone = mobilenet_v3_small(weights=weights)
        _replace_first_conv_to_grayscale(backbone)
        _apply_asymmetric_strides(backbone, keep_horizontal_after=3)

        self.cnn = backbone.features
        self.cnn_out_channels = 576  # MobileNetV3-Small final feature channels

        self.rnn = nn.LSTM(
            input_size=self.cnn_out_channels,
            hidden_size=rnn_hidden,
            num_layers=rnn_layers,
            bidirectional=True,
            batch_first=True,
            dropout=rnn_dropout if rnn_layers > 1 else 0.0,
        )
        self.head = nn.Linear(rnn_hidden * 2, num_classes)

    def freeze_early_backbone(self, freeze_until_block: int = 6) -> None:
        """Phase-1 warmup: freeze early CNN blocks while training upper CNN + BiLSTM + head."""
        for idx, block in enumerate(self.cnn):
            requires_grad = idx >= freeze_until_block
            for param in block.parameters():
                param.requires_grad = requires_grad

    def unfreeze_all(self) -> None:
        """Phase-2 full fine-tuning: unfreeze all layers."""
        for param in self.parameters():
            param.requires_grad = True

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        """Forward pass.

        Args:
            x: Input grayscale tensor of shape (B, 1, 64, 256) in [-1, 1].
        Returns:
            logits: Raw CTC logits of shape (B, T, num_classes) where T = 32 for W = 256.
        """
        feats = self.cnn(x)             # (B, 576, H', T) with H'=2, T=32
        seq = feats.mean(dim=2)         # (B, 576, T) — ONNX-safe height collapse
        seq = seq.permute(0, 2, 1)      # (B, T, 576)
        seq_out, _ = self.rnn(seq)      # (B, T, 512)
        logits = self.head(seq_out)     # (B, T, num_classes)
        return logits
