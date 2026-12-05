# Code style

Formatting is enforced by Spotless with ktlint. The IDE reads
[.editorconfig](../.editorconfig); the gate does not and reads the
`ktlintSettings` map in [build.gradle.kts](../build.gradle.kts). Keep both in
sync. Format with `./gradlew spotlessApply`, verify with `spotlessCheck`.

Rules agents get wrong:

- `intellij_idea` code style, 120-character lines, 4-space indent.
- Imports are one alphabetical block, no wildcards, no blank-line groups;
  `java.*` and `kotlinx.*` are sorted among the rest.
- Trailing commas on multi-line parameter and argument lists.
- The `backing-property-naming` rule is disabled on purpose for `_binding` and
  `_uiState`; follow that pattern in Fragments and ViewModels.
- Spotless also formats `*.gradle.kts`.
- Line endings are CRLF except `gradlew` and `*.sh`, see
  [.editorconfig](../.editorconfig) and [.gitattributes](../.gitattributes).
- Prefer `val`, immutable data classes and safe calls; do not use `!!`.
- Keep visibility narrow; omit redundant `public`.
- Layout text, colors and dimensions come from `res/values/`, not literals.
- No comments of any kind, see [general.md](general.md#no-comments-in-code).
