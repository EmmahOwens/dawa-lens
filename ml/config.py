"""Central configuration for Dawa Lens edge HTR training and ONNX export."""
from dataclasses import dataclass

# Fixed character alphabet (index 0 is reserved for the CTC blank token)
ALPHABET = (
    "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    "abcdefghijklmnopqrstuvwxyz"
    "0123456789"
    " -./+%()"
)


@dataclass(frozen=True)
class ModelConfig:
    img_height: int = 64
    img_width: int = 256
    in_channels: int = 1
    rnn_hidden: int = 256
    rnn_layers: int = 2
    rnn_dropout: float = 0.2
    pretrained_backbone: bool = True


@dataclass(frozen=True)
class TrainConfig:
    batch_size: int = 32
    warmup_epochs: int = 5
    finetune_epochs: int = 50
    warmup_lr: float = 1e-3
    backbone_lr: float = 2e-4
    head_lr: float = 1e-3
    weight_decay: float = 1e-4
    grad_clip: float = 5.0
    early_stop_patience: int = 8
    num_workers: int = 2
    seed: int = 42
    beam_width: int = 5
