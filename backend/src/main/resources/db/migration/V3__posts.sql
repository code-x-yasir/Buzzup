create table posts(id uuid primary key default gen_random_uuid(), author_id uuid not null references users on delete cascade,
  body text not null check (char_length(body) between 1 and 2000), created_at timestamptz not null default now());
create index on posts(created_at desc);
create table post_likes(post_id uuid references posts on delete cascade, user_id uuid references users on delete cascade,
  primary key(post_id, user_id));
create table comments(id uuid primary key default gen_random_uuid(), post_id uuid not null references posts on delete cascade,
  author_id uuid not null references users on delete cascade, body text not null check (char_length(body) between 1 and 500),
  created_at timestamptz not null default now());
create index on comments(post_id, created_at);
