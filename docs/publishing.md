# Publishing

## What ships

- `mod/build/libs/flipperino-<version>.jar` — the Fabric client mod.
- `dist/checksums.txt` — SHA-256 of the release jar.

## Required metadata

- Jar icon: `mod/src/main/resources/assets/flipperino/icon.png` (256×256, embedded).
- Platform icon: `docs/flipperino.png` (512×512), generated from `docs/flipperino.jpg` (2048×2048).
- License: MIT (`LICENSE`).
- Supported: Minecraft 26.2, Fabric Loader 0.20.1+, Fabric API 0.161.0+, Java 25.
- `fabric.mod.json` contains the icon, contact links, and dependency ranges.

## Automated GitHub release

Push a tag:

```bash
git tag v1.2.0
git push origin v1.2.0
```

`.github/workflows/release.yml` runs the tests, builds the remapped jar, writes
`dist/checksums.txt`, and creates the GitHub release. It can also be run manually from
**Actions → Release → Run workflow**.

## Modrinth

- Project: <https://modrinth.com/project/VSl8k6gZ>
- Project id: `VSl8k6gZ` (already set in `release.yml`).

1. Add the repository secret `MODRINTH_TOKEN` with a Modrinth API token that can manage the
   project.
2. Use `docs/flipperino.png` (512×512) as the project icon.
3. Upload the 1280×720 gallery images from `docs/modrinth/` in filename order. Captions are in
   `docs/modrinth/README.md`.
4. Tag a release. When `MODRINTH_TOKEN` is present, the `Publish to Modrinth` step uploads the jar
   and `CHANGELOG.md`; otherwise the step is skipped.
5. Manual fallback: upload `flipperino-<version>.jar` and `checksums.txt` yourself.

CurseForge is not used by this project.

## Pre-release checklist

- [ ] `cd mod && ./gradlew clean build` passes.
- [ ] `fabric.mod.json` version matches `mod/gradle.properties`.
- [ ] `README.md`, `docs/mod.md`, and `docs/architecture.md` version references match.
- [ ] `CHANGELOG.md` has an entry for the version.
- [ ] The icon is present and square.
- [ ] Test in a clean Minecraft 26.2 instance with only Fabric API.
- [ ] Tag `v<version>` and verify the GitHub release assets.
