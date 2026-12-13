---
title: "Demo seed uses packaged product JPEGs, not color blocks"
author: Theo
date: 2026-12-03
branch: develop
id: l-8ab5d386
scope: repo
status: active
src: agent
touches:
  - docs/demo-seed.md
  - src/main/java/com/catalog/common/api/CatalogPageResponse.java
  - src/main/java/com/catalog/seed/DemoCatalogSeeder.java
  - src/main/java/com/catalog/seed/DemoMediaFactory.java
  - src/main/java/com/catalog/storefront/RepeatableQuery.java
  - src/test/java/com/catalog/seed/DemoSeedIT.java
  - src/test/java/com/catalog/storefront/RepeatableQueryTest.java
---

## Decided
- Demo seed images are packaged JPEGs under src/main/resources/seed/images/ and uploaded as-is to the public Garage bucket. Product photos are studio shots; carousel banners are lifestyle 16:9 shots. No more AWT solid-color PNGs with a SKU label.
## Tried and ruled out
- Generating a colored rectangle at seed time: looks like a placeholder, not a catalog.
- Downloading Unsplash/Picsum on startup: needs network during bootRun and DemoSeedIT, and is not deterministic.
## Watch out
- The seeder still runs only when SKU DEMO-001 is missing. New photos appear only after dropping the DB (and public Garage objects if you want a clean bucket) then starting with APP_SEED_DEMO=true.
In the code:
- DemoMediaFactory.publicJpeg
- DemoCatalogSeeder persistProduct / carousel
- src/main/resources/seed/images/demo-001.jpg … demo-027.jpg and carousel-audio.jpg, carousel-photo.jpg, carousel-home.jpg
