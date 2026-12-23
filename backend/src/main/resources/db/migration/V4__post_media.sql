alter table posts add column media_url text, add column media_id text, add column media_type text check (media_type in ('image','video'));
alter table posts drop constraint posts_body_check;
alter table posts add constraint posts_content_check check (char_length(body) <= 2000 and (body <> '' or media_url is not null));
