/**
 * Search tokens for a service - the same algorithm as
 * android/.../util/SearchTokens.kt, so seeded and back-filled services are
 * found by the app's `array-contains` search. Keep the two in step.
 *
 *  - title, provider name and category: every fragment of 2-15 letters;
 *  - description: word beginnings only.
 * Each token is stored under "all:" and under the service's category.
 */
const MIN_LENGTH = 2;
const MAX_LENGTH = 15;
const MAX_DESCRIPTION_WORDS = 30;

export function searchWords(text: string): string[] {
  const words = text
    .toLowerCase()
    .split(/[^\p{L}\p{N}]+/u)
    .filter((word) => word.length >= MIN_LENGTH);
  return [...new Set(words)];
}

function fragments(word: string): string[] {
  const out: string[] = [];
  for (let start = 0; start <= word.length - MIN_LENGTH; start++) {
    for (let end = start + MIN_LENGTH; end <= Math.min(word.length, start + MAX_LENGTH); end++) {
      out.push(word.slice(start, end));
    }
  }
  return out;
}

function prefixes(word: string): string[] {
  const out: string[] = [];
  for (let length = MIN_LENGTH; length <= Math.min(word.length, MAX_LENGTH); length++) {
    out.push(word.slice(0, length));
  }
  return out;
}

export function serviceSearchTokens(
  title: string,
  description: string,
  category: string,
  providerName: string,
): string[] {
  const fragmentWords = [...searchWords(title), ...searchWords(providerName), ...searchWords(category)];
  const prefixWords = searchWords(description).slice(0, MAX_DESCRIPTION_WORDS);
  const pieces = new Set([...fragmentWords.flatMap(fragments), ...prefixWords.flatMap(prefixes)]);
  const tokens = new Set<string>();
  for (const piece of pieces) {
    tokens.add(`all:${piece}`);
    tokens.add(`${category}:${piece}`);
  }
  return [...tokens];
}
