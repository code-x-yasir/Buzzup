create table institutions(id uuid primary key default gen_random_uuid(), name text not null unique);
create table institution_domains(domain text primary key, institution_id uuid not null references institutions);
create table users(id uuid primary key default gen_random_uuid(), institution_id uuid not null references institutions,
  email text not null unique, full_name text not null, password_hash text not null, created_at timestamptz not null default now());
create index on users(institution_id);
create table email_otp_verifications(id uuid primary key, email text not null unique, full_name text not null,
  password_hash text not null, code_hash text not null, expires_at timestamptz not null,
  attempts int not null default 0, sent_at timestamptz not null default now());
create table refresh_tokens(token_hash text primary key, user_id uuid not null references users on delete cascade,
  expires_at timestamptz not null);
with i as (insert into institutions(name) values ('Siddaganga Institute of Technology') returning id)
insert into institution_domains select 'sit.ac.in', id from i;
