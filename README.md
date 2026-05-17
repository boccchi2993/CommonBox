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
drop table if exists items;
drop table if exists places;

create table places (
  id uuid primary key default gen_random_uuid(),
  household_id text not null,
  slug text not null,
  name text not null,
  deleted_at timestamptz,
  created_at timestamptz default now(),
  unique (household_id, slug)
);

create table items (
  id uuid primary key default gen_random_uuid(),
  household_id text not null,
  place_id uuid references places(id) on delete cascade,
  name text not null,
  quantity text,
  note text,
  deleted_at timestamptz,
  created_at timestamptz default now(),
  updated_at timestamptz default now()
);

create index idx_places_household_slug
on places (household_id, slug);

create index idx_items_active_by_household_created
on items (household_id, created_at desc)
where deleted_at is null;

create index idx_items_active_by_place_created
on items (household_id, place_id, created_at desc)
where deleted_at is null;

alter table places enable row level security;
alter table items enable row level security;
create policy "allow_all" on places for all using (true) with check (true);
create policy "allow_all" on items for all using (true) with check (true);
```

> **Migration**: If upgrading from an older schema, run:
> ```sql
> alter table places add column if not exists deleted_at timestamptz;
> ```

> **RPC function**: Soft-delete a place and all its items in one transaction:
> ```sql
> create or replace function soft_delete_place(p_place_id uuid, p_household_id text)
> returns void
> language plpgsql
> as $$
> begin
>   update items
>   set deleted_at = now()
>   where place_id = p_place_id
>     and household_id = p_household_id
>     and deleted_at is null;
> 
>   update places
>   set deleted_at = now(),
>       slug = '_deleted_' || p_place_id::text
>   where id = p_place_id
>     and household_id = p_household_id
>     and deleted_at is null;
> end;
> $$;
> ```

> **Security note**: These RLS policies are permissive and intended only for private MVP testing.
> The app filters rows by `household_id` at the query level, but this is not a security boundary.
> Before using CommonBox in a public or multi-tenant environment, replace these policies with real
> authentication-based RLS, for example by using Supabase Auth and checking JWT claims
> or household membership tables.

### 2. NFC Tags

Write each NFC tag with an NDEF URI record:

```
commonbox://place/{your-slug}
```

Examples: `commonbox://place/fridge-middle`, `commonbox://place/shelf-a1`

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
