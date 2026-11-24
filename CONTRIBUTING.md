# Contributing to Box It Up (BIU)

Thank you for helping improve **Box It Up (BIU)**! Please follow these guidelines so pull requests merge cleanly.

## Development Setup

1. **JDK**: Install **Java 25** (matching Minecraft 26.3's target toolchain). Set `JAVA_HOME` accordingly.
2. **Decompiled Reference & API Anchors**:
   - All `net.minecraft.*`, `net.neoforged.*`, and `snownee.jade.*` imports in `src/main/java` must match Minecraft 26.3 / NeoForge `26.3.0.103+` signatures verified against `.ref/` and recorded in `docs/API_ANCHORS.md`.
   - Legacy patterns (`IItemHandler`, `ItemStackHandler`, `BakedModel`, pre-1.21 item NBT) are blocked by `scripts/api-guard.sh`.
3. **Compile & Run Checks Before Submitting**:
   ```bash
   scripts/anchor-verify.sh && scripts/api-guard.sh && scripts/stub-guard.sh
   ./gradlew compileJava compileGametestJava compileCompatTestJava jar --no-daemon
   ./gradlew runGameTestServer -Dff.test.filter=all --no-daemon
   scripts/smoke-client.sh
   ```

## Design Rules

- **Item Conservation First**: Never introduce resource multiplication, buffer duplication, or lossy unsealing.
- **Preserve Existing Namespace**: Keep `modId = "freezefactory"` and public API classes under `dev.jackmeds.freezefactory.api` backwards-compatible for existing saves and addon integrations.
- **SVG Texture Discipline**: Keep vector sources in `docs/design/svg/` synced via `scripts/render-assets.py` when adjusting block/item art or UI branding.
- **No Unreviewed Stubs**: `scripts/stub-guard.sh` rejects `TODO`, `FIXME`, `UnsupportedOperationException`, and uncommented empty `@Override` methods in `src/main/java`.

## Pull Requests

- Use the provided [Pull Request Template](.github/PULL_REQUEST_TEMPLATE.md).
- Include test results (and screenshots if touching client rendering).
- Keep all repository documentation and PR messages in English.
