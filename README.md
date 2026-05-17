# CommonBox

A minimal Android app for managing physical items via NFC tags, backed by Supabase.

Each NFC tag represents a physical location (`commonbox://place/{slug}`). Scan a tag to see what's stored there and add new items.

## Features

- **NFC-driven** — tap a tag to jump to its location page
- **Supabase backend** — items and places synced in real-time via REST API
- **Soft delete** — items are marked deleted, never permanently removed
- **First-launch config** — enter your Supabase credentials once, saved securely in DataStore
- **Material 3** — built with Jetpack Compose

## Screens

| First Launch | Home | Place Detail |
|---|---|---|
| Config screen (URL / API Key / Household ID) | Item cards with place name & timestamp | Items at this location + Add FAB |

## Setup

### 1. Supabase

Run this SQL in your Supabase SQL Editor:

```sql
create table places (
  id uuid primary key default gen_random_uuid(),
  slug text unique not null,
  name text not null,
  created_at timestamptz default now()
);

create table items (
  id uuid primary key default gen_random_uuid(),
  place_id uuid references places(id) on delete cascade,
  name text not null,
  quantity text,
  note text,
  deleted_at timestamptz,
  created_at timestamptz default now(),
  updated_at timestamptz default now()
);

alter table places enable row level security;
alter table items enable row level security;
create policy "allow_all" on places for all using (true) with check (true);
create policy "allow_all" on items for all using (true) with check (true);
```

### 2. NFC Tags

Write each NFC tag with an NDEF URI record:

```
commonbox://place/{your-slug}
```

Examples: `commonbox://place/fridge-middle`, `commonbox://place/shelf-A1`

### 3. App

Build & install:

```bash
./gradlew assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

On first launch, enter:
- **Supabase URL** — `https://<project>.supabase.co`
- **Publishable Key** — your anon key from Supabase Dashboard → Settings → API
- **Household ID** — any identifier for your household

## Tech Stack

| Layer | Technology |
|---|---|
| UI | Jetpack Compose + Material 3 |
| Navigation | Compose Navigation |
| Network | OkHttp + kotlinx.serialization (Supabase REST / PostgREST) |
| Local storage | DataStore Preferences |
| NFC | Android NFC API (foreground dispatch + NDEF parsing) |
| Architecture | MVVM (ViewModel + Repository) |

## License

MIT
