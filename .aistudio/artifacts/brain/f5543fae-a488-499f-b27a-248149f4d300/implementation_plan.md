# VehiclesDB Offline Vehicle Catalog Integration

Import your uploaded **VehiclesDB `2026.12.2`** dataset (6,861 cars and vans across 381 makes) directly into ApexOBD as a fast, 100% offline database keyed by canonical VehiclesDB IDs (like `car/volkswagen/golf` and `van/ford/transit`), paired with an easy-to-read Make dropdown, search bar, model list, and visible CC BY 4.0 attribution.

## User Review & Critical Decisions

> [!IMPORTANT]
> All major product choices have been confirmed from your answers. Please review the plan below and approve to start building.

- **Confirmed Decision 1 — Vehicle Scope**: Bundle **Cars and Vans only** (`6,049` cars + `812` vans = **6,861 models** across **381 makes**), keeping APK size lean while covering every everyday passenger car and commercial van.
- **Confirmed Decision 2 — Offline Only**: Use a **100% offline bundled dataset** with no live API calls, no internet requirement in the car, and no API keys needed.
- **Confirmed Decision 3 — Garage Picker UX**: Provide a **Make dropdown**, **search bar**, and **scrollable model list** (with optional All / Cars / Vans filter pills) designed for comfortable, large, high-contrast reading.
- **Confirmed Decision 4 — Attribution & Keying Compliance**:
  - Every catalog entry is keyed by its canonical **VehiclesDB `id`** (`{kind}/{make_slug}/{model_slug}`), never by display name.
  - Former/renamed IDs (`former_ids`) and aliases (e.g., `Rabbit`, `Tucson ix35 LM`) are stored and searchable so old names still resolve cleanly.
  - A visible, clickable **`Vehicle data by VehiclesDB`** link (`https://vehiclesdb.com`) appears wherever the catalog data is displayed, fulfilling the CC BY 4.0 requirement.

## 1. Overview & Core Concept

- **What It Does**: Replaces the small hand-curated 50-car list with the official VehiclesDB registration-backed catalog of **6,861 cars and vans across 381 makes**, stored locally in a fast searchable Room database.
- **Target Audience / Persona**: Drivers and DIY mechanics who want to pick their exact make and model effortlessly on a phone inside the car, with clear large text and zero red colors.
- **Key Value**: Reliable global coverage (including vans, regional models, and renamed models like Hyundai ix35 / Tucson ix35 LM), instant offline lookup with zero waiting or network dependency, and smart OBD-II protocol defaults (such as CAN 11-bit vs CAN 29-bit for Honda) automatically applied when saving a profile.

## 2. User Experience & Visual Design

- **Key User Flows**:
  1. Open **Menu → Connection & Vehicle Garage**.
  2. Tap **Browse 6,800+ Cars & Vans** to open the full Vehicle Catalog picker.
  3. Pick a manufacturer from the **Make dropdown** (searchable across all 381 makes, showing model counts), optionally tap **All / Cars / Vans**, or type directly into the **Search bar** (matches model name, make name, alias, body type, or canonical ID).
  4. Browse the **Model list** sorted by popularity and name. Each row shows the model name, year range (when available), body type pill, Car/Van badge, and canonical ID caption.
  5. Tap a model to save it as a **Vehicle Profile** (keyed by its canonical VehiclesDB ID) and immediately make it active in the Cockpit and Garage.
  6. Tap the visible **`Vehicle data by VehiclesDB`** link in the footer anytime to open `https://vehiclesdb.com` in the browser.
- **Visual Identity & Theme**:
  - Preserves ApexOBD's existing calm, high-contrast **slate-navy** palette (`#0E1525` background, `#1A253A` cards, `#38BDF8` sky-blue primary accent, `#34D399` emerald ready states, `#FBBF24`/`#F59E0B` warm amber-gold warnings) with **zero red colors** anywhere.
  - Uses the app's existing enlarged **45+-friendly typography** (honoring the user's Display Text Size setting in Settings), generous spacing, and minimum `48.dp` touch targets on every dropdown, chip, button, and row.
- **Interactive Feedback & Motion**:
  - Brief non-blocking progress indicator if the one-time first-launch catalog import is still finishing (typically under half a second).
  - Empty-search hint when a query matches zero models with a one-tap **Clear Search** button.
  - Toast confirmation when a vehicle profile is saved and activated (e.g., `Saved Volkswagen Golf (car/volkswagen/golf)`).

## 3. Key Product Decisions & Trade-Offs

- **Dedicated Catalog Database vs. Modifying Existing User Database**
  - *Chosen Approach*: Store the 6,861 imported VehiclesDB records in a **separate local Room database** dedicated to the read-only catalog, while keeping the existing user database (saved trips and chosen vehicle profiles) completely untouched at version 1.
  - *Why*: Eliminates any chance of database migration crashes on your phone when upgrading from the previous APK, keeps saved trips safe, and makes future VehiclesDB dataset updates as simple as replacing the bundled dataset file and bumping the catalog version marker.
  - *Alternatives Considered*: Adding a table to the existing database (risks schema mismatch for existing local installs); parsing the 9.1 MB raw JSON on every launch (slow and wastes RAM/APK space).
- **Pre-Filtered Compact CSV Asset vs. Full 9.1 MB JSON**
  - *Chosen Approach*: Extract only `car` and `van` rows from your uploaded VehiclesDB `2026.12.2` CSV into a compact bundled asset (~0.5 MB uncompressed, far smaller inside the APK) containing canonical IDs, make/model names and slugs, kind, body types, years, aliases, former IDs, and popularity rank.
  - *Why*: Cuts bundled data size by over 90% compared to the raw JSON while preserving 100% of the fields needed for fast filtering, search, alias resolution, and attribution.
- **ID-First Storage & Former ID Lookup**
  - *Chosen Approach*: Use `{kind}/{make_slug}/{model_slug}` as the primary key in the catalog table **and** as the saved profile ID when the user picks a vehicle. Also index `former_ids` so searching legacy names like `tucson-ix35-lm` finds `car/hyundai/ix35`.
  - *Why*: Matches VehiclesDB's contract strictly so display-name updates never break saved profiles.
- **Zero-Red Credit Footer**
  - *Chosen Approach*: Show a clean, subtle, clickable **`Vehicle data by VehiclesDB`** footer inside both the Vehicle Catalog dialog and the Garage Vehicle Profiles card.
  - *Why*: Satisfies CC BY 4.0 attribution clearly without cluttering the Cockpit gauges.

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

- **Architecture & Component Diagram**:

```text
┌────────────────────────────────────────────────────────────────────┐
│  Bundled Asset (VehiclesDB v2026.12.2 · Cars & Vans · 6,861 rows)  │
└───────────────────────────────┬────────────────────────────────────┘
                                │ One-time background import
                                ▼
┌────────────────────────────────────────────────────────────────────┐
│  Local Catalog Room DB (keyed on canonical id: kind/make/model)    │
│  • Indexes on make_slug, kind, and popularity_decile               │
│  • Reactive Flow queries: Makes list, Filtered Models, ID lookup   │
└───────────────────────────────┬────────────────────────────────────┘
                                │ Repository abstraction
                                ▼
┌────────────────────────────────────────────────────────────────────┐
│  MainViewModel (StateFlow: makes, kindFilter, selectedMake, query) │
│  • Handles debounced search & Make dropdown selection              │
│  • Converts chosen Catalog entry → Saved VehicleProfile (same id)  │
└───────────────────────────────┬────────────────────────────────────┘
                                │ collectAsStateWithLifecycle
                                ▼
┌────────────────────────────────────────────────────────────────────┐
│  Garage Screen & Vehicle Catalog Picker Modal                      │
│  • Make Dropdown (381 makes + counts) + Search Bar + All/Car/Van   │
│  • Model List (popularity-sorted, body/kind pills, canonical id)   │
│  • Clickable CC BY 4.0 Credit: "Vehicle data by VehiclesDB"        │
└────────────────────────────────────────────────────────────────────┘
```

- **Data Model & State**:
  - **Catalog Vehicle Entity** (primary key: `id`, e.g., `car/volkswagen/golf`): `kind` (`car` | `van`), `makeSlug`, `makeName`, `modelSlug`, `modelName`, `bodyTypes`, `yearStart`, `yearEnd`, `aliases`, `formerIds`, `popularityDecile`.
  - **Catalog Make Summary**: `makeSlug`, `makeName`, `modelCount` (returned reactively for the Make dropdown).
  - **Existing User Vehicle Profile**: Reused unchanged — when selecting a catalog vehicle, its `id` is set to the canonical VehiclesDB `id`, its protocol defaults smartly by make/year (e.g., `ATSP7` CAN 29-bit for Honda, `ATSP6` CAN 11-bit for modern CAN cars, `ATSP0` auto-detect for older/universal models), and realistic RPM/redline defaults are derived from kind/name.
  - **UI Filter State**: `selectedKind` (`ALL` / `car` / `van`), `selectedMakeSlug` (nullable = all makes), `searchQuery`, `catalogCount`, and `isCatalogLoading`.
- **Interactive Component & State Mapping**:
  - **Make Dropdown** → sets `selectedMakeSlug`, refreshes reactive model query, supports quick clear back to *All Makes*.
  - **Search Bar** → matches `modelName`, `makeName`, `aliases`, `formerIds`, `bodyTypes`, or `id`; includes one-tap clear button.
  - **All / Cars / Vans Chips** → toggles `kind` filter and updates dropdown make counts accordingly.
  - **Model Row Tap** → maps row to a `VehicleProfile` keyed by canonical `id`, saves to existing user profiles database (or selects if already saved), activates it immediately, and closes the picker with a confirmation toast.
  - **Attribution Link Tap** → launches `https://vehiclesdb.com` safely via Android `ACTION_VIEW` intent (with graceful fallback if no browser is present).
- **Future Maintenance**:
  - Because the catalog importer checks a stored dataset version marker (`2026.12.2`), dropping in a newer VehiclesDB CSV release and bumping that version automatically refreshes the local catalog on next launch without touching saved trips or user profiles.
  - The dataset is also compatible with the standalone open-source reference repository you shared (`zakwakian/obd2-reader`), though all vehicle make/model records come cleanly from the official VehiclesDB release you uploaded.
