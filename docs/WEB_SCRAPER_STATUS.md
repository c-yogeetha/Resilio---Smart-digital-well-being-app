# Web Scraper — Release Status

**Status: not present in the current Resilio repository.**

A source-level search of the current `main` branch and all fetched project branches found no scraper/crawler implementation, scraper configuration, scraping dependencies or scraper run instructions. The available project history/context also did not identify a separate scraper path.

The following project assets are not scrapers:

- `research-data/resilio-ml-handoff/prepare_resilio_data.py` reads a local CSV and validates/transforms it; it does not fetch or scrape a website.
- The Kaggle CSV mirror is a published static file source. Downloading that CSV is not the same as maintaining a web-scraping pipeline.
- Android `UsageStatsManager` / `UsageEvents` collect on-device usage data; they do not scrape websites.

No placeholder scraper has been fabricated and no scraper functionality is claimed in this release. To preserve a previously created scraper, its separate repository URL or exact file/path and intended target source must be supplied, then it can be brought into version control with its dependencies, attribution, terms-of-use checks and run instructions.
