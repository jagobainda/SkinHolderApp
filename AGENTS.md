# Agent documentation index

Read the documents below before the corresponding work. Follow links explicitly;
this index does not load their contents. Paths are relative to this repository.

## Mandatory rule: no comments in code

Never write a single comment in source code: no `//`, `/* */`, KDoc `/** */`,
`<!-- -->` in XML resources or layouts, no `#`. This includes tests, Gradle
files and scripts.

- If a comment would excuse or explain confusing code, fix the code instead in
  the simplest way (rename, extract, simplify).
- If it would record a technical decision that is not obvious from the code,
  add a short ADR in [.agents/decisions/](.agents/decisions/) instead.
- When you change code that carries an existing comment, remove the comment.
- Why: agents read comments instead of the code, trust them and stop reviewing
  the code critically, so bugs that contradict a comment go unnoticed.

Details: [general.md](.agents/general.md#no-comments-in-code).

## Topics

| When | Read |
| --- | --- |
| Every task | [.agents/general.md](.agents/general.md) |
| Branching, committing or opening a PR | [.agents/workflow.md](.agents/workflow.md) |
| Changing application code, DI, networking or authentication | [.agents/architecture.md](.agents/architecture.md) |
| Changing ViewModels, coroutines, navigation or process-death behavior | [.agents/state-and-lifecycle.md](.agents/state-and-lifecycle.md) |
| Writing Kotlin, Gradle or XML | [.agents/code-style.md](.agents/code-style.md) |
| Writing or editing tests | [.agents/testing.md](.agents/testing.md) |
| Building, validating or changing build, CI or dependencies | [.agents/build-and-validation.md](.agents/build-and-validation.md) |
| Changing agent documentation or recording a decision | [.agents/documentation.md](.agents/documentation.md) |

## Decisions

| Topic | Read |
| --- | --- |
| Refresh token storage | [.agents/decisions/0001-refresh-token-storage-datastore-keystore.md](.agents/decisions/0001-refresh-token-storage-datastore-keystore.md) |
| Steam market price requests | [.agents/decisions/0002-steam-market-requests.md](.agents/decisions/0002-steam-market-requests.md) |
| CSFloat price list | [.agents/decisions/0003-csfloat-public-price-list.md](.agents/decisions/0003-csfloat-public-price-list.md) |
| Buff prices and API v2 | [.agents/decisions/0004-buff-market-and-api-v2.md](.agents/decisions/0004-buff-market-and-api-v2.md) |
| Loading skeleton dimensions | [.agents/decisions/0005-loading-skeleton-dimensions.md](.agents/decisions/0005-loading-skeleton-dimensions.md) |
| Add item sheet scrolling and name marquee | [.agents/decisions/0006-add-item-sheet-scrolling-and-name-marquee.md](.agents/decisions/0006-add-item-sheet-scrolling-and-name-marquee.md) |

## Source references

Each package under `app/src/main/java/dev/jagoba/skinholder/` has a `README.md`
(Spanish) describing its purpose; link them instead of copying them.
