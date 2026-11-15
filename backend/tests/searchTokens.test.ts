import { searchWords, serviceSearchTokens } from "../src/utils/searchTokens";

// Mirrors android/.../SearchTokensTest.kt - the seed must index services
// exactly the way the app searches them.
describe("serviceSearchTokens", () => {
  const tokens = serviceSearchTokens("Laptop repair", "Screens, batteries and viruses", "tech", "Thabo Dlamini");

  it("indexes title words from the start and the middle", () => {
    expect(tokens).toEqual(expect.arrayContaining(["all:lap", "all:laptop", "all:top", "tech:pair"]));
  });

  it("indexes the provider's name and the category", () => {
    expect(tokens).toEqual(expect.arrayContaining(["all:thabo", "tech:lamin", "all:tech"]));
  });

  it("indexes description words by their beginnings only", () => {
    expect(tokens).toEqual(expect.arrayContaining(["all:batt", "all:viruses"]));
    expect(tokens).not.toContain("all:ruses");
  });

  it("ignores single letters and punctuation", () => {
    expect(serviceSearchTokens("A + B!", "", "", "")).toEqual([]);
  });

  it("caps fragments at 15 characters", () => {
    const long = serviceSearchTokens("internationalisation", "", "other", "");
    expect(long).toContain("all:international");
    expect(long).not.toContain("all:internationalisation");
  });
});

describe("searchWords", () => {
  it("splits on anything that isn't a letter or digit and de-duplicates", () => {
    expect(searchWords("Maths-maths, 101!")).toEqual(["maths", "101"]);
  });
});
