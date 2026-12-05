# General rules

- Write code, documentation, commits, branch names and PR text in English.
  User-facing strings stay in `res/values/strings.xml`.
- Keep changes within the requested scope. Make the minimal change that solves
  the task; do not refactor, rename or reformat untouched code.
- Follow the architecture in [architecture.md](architecture.md) and the syntax
  patterns of the surrounding code. Reuse existing helpers before adding new
  ones (DRY); do not duplicate logic across ViewModels or repositories.
- Treat warnings as failures. Do not add suppressions, disable tests or widen
  visibility to make a change pass.
- Never log passwords, access tokens or refresh tokens. HTTP logging is
  `BASIC` in debug builds only, with the `Authorization` header redacted.
- Keep secrets (keystores, signing credentials, `local.properties`, tokens) out
  of versioned files.
- Do not change `versionCode` or `versionName` in feature or fix work.
- Do not commit, push, open a PR or merge unless explicitly requested. Git
  actions follow [workflow.md](workflow.md).
- Before handing off, run the gates in
  [build-and-validation.md](build-and-validation.md). Report commands that
  could not run and their actual errors; do not claim success from an earlier run.
- Report conflicting instructions instead of silently choosing a weaker rule.

## No comments in code

Never write a single comment in source code: no `//`, `/* */`, KDoc `/** */`,
`<!-- -->` in XML resources or layouts, no `#`. This applies to Kotlin, tests,
Gradle files, XML, ProGuard rules, properties and scripts.

- A comment that would excuse or explain confusing code is a signal to fix the
  code: rename, extract a function, simplify. Do it in the simplest way,
  following the minimal-change and DRY rules above.
- A technical decision that is not obvious from the code goes in a short ADR
  under [decisions/](decisions/), see [documentation.md](documentation.md). Do
  not document what the code already says.
- When you edit code that carries a comment, delete the comment, even if it
  looks useful. Move any real rationale to an ADR.
- Do not leave commented-out code or TODO markers.
- Why: agents tend to read comments instead of the code, trust them and stop
  reviewing the code critically, so bugs that contradict a comment go unnoticed.
- Existing comments in the repository predate this rule. Remove them only in
  files you are already changing; do not sweep the repository unasked.
