alter table users add column avatar_url text, add column avatar_id text;
create table messages(id uuid primary key default gen_random_uuid(), sender_id uuid not null references users on delete cascade,
  recipient_id uuid not null references users on delete cascade, body text not null check (char_length(body) between 1 and 2000),
  created_at timestamptz not null default now(), read_at timestamptz);
create index on messages(sender_id, recipient_id, created_at);
create index on messages(recipient_id, sender_id, created_at);
