# Contributing to Mouse-mouse Unofficial

Thanks for helping keep this mod alive!

## Reporting a bug

1. Use one of the [issue templates](.github/ISSUE_TEMPLATE).
2. Always attach `logs/latest.log` from the affected instance (and a crash report if there is one).
3. Say which loader you use (NeoForge / Fabric), Minecraft version and mod version.
4. If the bug involves two instances, describe what each window was doing.

## Development setup

- Java 21 (Temurin recommended)
- Fork this repository, then clone your fork locally
- `./gradlew :neoforge:build :fabric:build`

You can run the dev client with `./gradlew :neoforge:runClient` — or the two-instance setup with
`:neoforge:runClientA` + `:neoforge:runClientB`.

## Code guidelines

- Code shared by both loaders lives in `common/`; loader-specific glue in `neoforge/` and `fabric/`.
- Keep `mod_id = mouse` — it preserves keybinds and configs of existing installs.
- Every bug fix should reference the issue number in the commit message,
  e.g. `Fix stuck injected input after screen change (#2)`.
- Update [CHANGELOG.md](CHANGELOG.md) under the *Unreleased* section when your change
  affects players or releases.

## Branching and releases

- `main` — always buildable, releases are tagged from it
- feature branches: `fix/...`, `feature/...`
- A release is a git tag `v<version>` (e.g. `v1.0.4`); GitHub Actions builds both jars and
  attaches them to the release automatically.

## License

By contributing you agree that your contributions are licensed under GPL-3.0-only,
same as the rest of the project.
