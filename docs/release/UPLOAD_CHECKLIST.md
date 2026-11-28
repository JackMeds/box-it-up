# Master Release & Pre-Upload Checklist — Box It Up (BIU) `v0.2.0`

Everything required to publish **Box It Up (BIU)** on **GitHub**, **Modrinth**, and **CurseForge** is prepared locally and 100% English. Follow the steps below without needing any extra asset generation.

---

## 0. One-Time Personalization Check

- Confirm your target GitHub repository URL (`https://github.com/jackmeds/box-it-up` is configured in `src/main/resources/META-INF/neoforge.mods.toml`, `docs/release/modrinth/METADATA.md`, and `docs/release/curseforge/METADATA.md`). Update `jackmeds/box-it-up` if you create the repo under a different handle/slug, then rebuild `jar`.

---

## 1. Release Artifacts Inventory

| Asset / File | Exact Path | Dimensions / Details |
|---|---|---|
| **Mod JAR** | `build/libs/freezefactory-0.2.0.jar` | Verified JAR (`unzip -tq` clean), includes embedded `icon.png`, MIT `LICENSE` reference, SVG-rasterized textures, `en_us.json` & `zh_cn.json` (182/182 keys) |
| **License** | `LICENSE` | Standard MIT License (2026) |
| **Mod Icon (Avatar)** | `docs/release/assets/icon_512.png` | 512×512 PNG (also embedded as `src/main/resources/icon.png`) |
| **Hero Banner** | `docs/release/assets/banner_1920x600.png` | 1920×600 PNG |
| **MSPT Scaling Chart** | `docs/release/assets/performance_comparison.png` | 1600×900 PNG backed by `docs/release/benchmark_data.json` |
| **Vector SVG Masters** | `docs/design/svg/*.svg` | 27 vector SVG source files (`biu_icon.svg`, `biu_banner.svg`, `performance_comparison.svg`, CR-4 & CR-5 blocks/items, CTM/field sheets) |
| **14 English Screenshots** | `docs/screenshots/01_*.png` .. `14_*.png` | 14 real-client 1280×720 PNGs (`lang:en_us`) |

---

## 2. GitHub Repository Setup

All GitHub files live cleanly in the repository root, `docs/`, and `.github/`:
- [x] `README.md` (banner, badges, benchmark chart + table, 14-shot visual showcase, full feature guide including Blueprints, Packaged Factories, Assemblers, Tier 1–3 Anti-Exploit, Datapacks/SPI/KubeJS, 7-item recipes, `/biu` commands, build instructions, MIT license)
- [x] `docs/modpacks/DATAPACK_AND_KUBEJS.md` (datapack JSON schema, `MultiRecipeExecutor`, `ResourceChannelRegistry` SPI, `/biu blueprint export`, KubeJS bridge)
- [x] `CHANGELOG.md` (`v0.2.0` + `v0.1.0`)
- [x] `CONTRIBUTING.md` (Java 25 + guard scripts + `.ref/` anchor rules)
- [x] `LICENSE` (MIT)
- [x] `.github/ISSUE_TEMPLATE/bug_report.yml` & `mod_compat.yml`
- [x] `.github/PULL_REQUEST_TEMPLATE.md`

Recommended publish commands when ready:
```bash
git remote add origin https://github.com/<your-user>/box-it-up.git
git push -u origin main
git tag -a v0.2.0 -m "Box It Up (BIU) 0.2.0"
git push origin v0.2.0
```
Attach `build/libs/freezefactory-0.2.0.jar` and `CHANGELOG.md` notes to GitHub Release `v0.2.0`.

---

## 3. Modrinth Submission

Everything is ready in `docs/release/modrinth/`:
1. Open **Modrinth → Project / New Version** and copy every field from `docs/release/modrinth/METADATA.md` (Name: `Box It Up (BIU)`, Slug: `box-it-up`, MIT, NeoForge 26.3, Client & Server).
2. Upload icon `docs/release/assets/icon_512.png`.
3. Paste `docs/release/modrinth/DESCRIPTION.md` into Description.
4. Upload all 16 gallery images in the exact order listed in `docs/release/modrinth/METADATA.md` (`banner_1920x600.png`, `performance_comparison.png`, and `docs/screenshots/01..14`).
5. Create Version `0.2.0`, upload `build/libs/freezefactory-0.2.0.jar`, mark `Jade` and `KubeJS` as Optional Dependencies, paste `docs/release/modrinth/CHANGELOG_v0.2.0.md`, and submit for review.

---

## 4. CurseForge Submission

Everything is ready in `docs/release/curseforge/`:
1. Open **CurseForge → Project / Upload File** and fill exact fields from `docs/release/curseforge/METADATA.md`.
2. Upload logo `docs/release/assets/icon_512.png`.
3. Upload images from `docs/release/assets/` and `docs/screenshots/` (`01..14`) under the CurseForge **Images** tab.
4. Paste `docs/release/curseforge/DESCRIPTION.html` (via Source View `<>`, replacing the image placeholders with the uploaded CurseForge image URLs) or `DESCRIPTION.md`.
5. Upload `build/libs/freezefactory-0.2.0.jar`, paste `docs/release/curseforge/CHANGELOG_v0.2.0.md`, mark `Jade` and `KubeJS` as Optional Dependencies, and submit.
