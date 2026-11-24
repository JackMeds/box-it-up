## Summary

Describe what this pull request changes and why.

## Checklist

- [ ] `scripts/anchor-verify.sh && scripts/api-guard.sh && scripts/stub-guard.sh` pass with exit 0
- [ ] `./gradlew compileJava compileGametestJava compileCompatTestJava jar --no-daemon` succeeds
- [ ] `./gradlew runGameTestServer -Dff.test.filter=all --no-daemon` passes all tests
- [ ] `scripts/smoke-client.sh` passes
- [ ] Public documentation, localization (`en_us.json`), and visual assets are updated if behavior changed
