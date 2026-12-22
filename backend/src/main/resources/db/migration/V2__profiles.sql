create table user_profiles(user_id uuid primary key references users on delete cascade, username text not null unique,
  department text, semester int check (semester between 1 and 10), bio text,
  interests text[] not null default '{}', discoverable boolean not null default true);
alter table users add column last_active_at timestamptz not null default now();
create table follows(follower_id uuid references users on delete cascade, followee_id uuid references users on delete cascade,
  created_at timestamptz not null default now(), primary key(follower_id, followee_id), check (follower_id <> followee_id));
create index on follows(followee_id);
create table user_blocks(blocker_id uuid references users on delete cascade, blocked_id uuid references users on delete cascade,
  primary key(blocker_id, blocked_id));
create table recommendation_interactions(user_id uuid references users on delete cascade, target_id uuid references users on delete cascade,
  action text not null check (action in ('FOLLOW','DISMISS')), created_at timestamptz not null default now(),
  primary key(user_id, target_id, action));
