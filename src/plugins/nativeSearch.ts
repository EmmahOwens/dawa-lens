/**
 * NativeSearch — offline drug name fuzzy search backed by the Rust `dawa-search` crate.
 *
 * Executed via WebAssembly (`/wasm/dawa_search.wasm`), using Rust Jaro-Winkler similarity
 * ranking over the bundled Uganda Essential Medicines List (EMLU).
 *
 * Results are returned in < 1 ms with no network call, enabling true offline autocomplete.
 */
import { initDawaWasm, wasmFuzzySearch } from "@/lib/dawaWasm";

export interface DrugSearchResult {
  name: string;
  score: number;   // 0-1 Jaro-Winkler similarity
  rxcui?: string;  // RxNorm CUI if known
}

export interface NativeSearchPlugin {
  fuzzySearch(options: { query: string; limit?: number }): Promise<{ results: DrugSearchResult[] }>;
  isAvailable(): Promise<{ available: boolean }>;
}

export const NativeSearch: NativeSearchPlugin = {
  async isAvailable(): Promise<{ available: boolean }> {
    const ready = await initDawaWasm();
    return { available: ready };
  },

  async fuzzySearch(options: { query: string; limit?: number }): Promise<{ results: DrugSearchResult[] }> {
    await initDawaWasm();
    const raw = wasmFuzzySearch(options.query || "", options.limit ?? 8) || [];
    const results: DrugSearchResult[] = raw.map((item) => {
      const entry: DrugSearchResult = {
        name: item.name,
        score: item.score,
      };
      if (item.rxcui) {
        entry.rxcui = item.rxcui;
      }
      return entry;
    });
    return { results };
  },
};
