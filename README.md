# Git Flow Integration (Maintained)

git-flow (AVH edition) commands in JetBrains IDEs 2025.3 and later: start, finish, publish and track features,
bugfixes, releases and hotfixes from the status-bar widget or **Git → Gitflow**.

This is a maintained fork of [OpherV/gitflow4idea](https://github.com/OpherV/gitflow4idea) (Apache-2.0), whose last
release (0.7.7, August 2021) stops at IDE build 212. All credit for the original plugin goes to Opher Vishnia and its
contributors; their copyright notices are kept in the source files.

## Requirements

- A JetBrains IDE 2025.3 or later with the bundled Git plugin.
- [git-flow AVH](https://github.com/petervanderdoes/gitflow-avh) on the PATH (`git flow version` must print
  `… (AVH Edition)`). The original nvie git-flow 0.4.1 is not supported.

## Changes from gitflow4idea 0.7.7

- Builds against IntelliJ Platform 2025.3 (`since-build 253`, no upper bound).
- Custom `git flow init`: the chosen branch names and prefixes are written to `git config gitflow.*` and
  `git flow init -d` is run (the old code typed answers into the interactive prompt through an API that is now
  private). Tested end to end against git-flow AVH 1.12.3, including re-init with `-f`.
- Removed status-bar and data-context overrides that no longer exist in the platform; no internal API left
  (JetBrains Plugin Verifier: compatible with IntelliJ IDEA 2025.3.1 and 2026.3.1).
- Plugin id `dev.arvtek.gitflow`, so it installs next to, not over, the original.

## Build

JDK 21:

```
./gradlew buildPlugin      # build/distributions/gitflow-maintained-<version>.zip
./gradlew test -PgitflowBin=/path/to/git-flow/bin   # end-to-end tests against a real git-flow AVH
./gradlew verifyPlugin
```

## Licence

Apache License 2.0, see [LICENSE.txt](LICENSE.txt). Modified files are marked by this repository's history.
