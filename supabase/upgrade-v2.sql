begin;
alter table public.profiles add column if not exists info jsonb not null default '{}'
  check (jsonb_typeof(info) = 'object' and octet_length(info::text) <= 4000);
create or replace function public.api_fields(p_kind text) returns text[]
language sql immutable parallel safe set search_path = public as $$
  select case p_kind
    when 'profile' then array['displayName:display_name:text', 'birthday:birthday:date', 'avatarUrl:avatar_url:text',
                              'info:info:jsonb']
    when 'sharing' then array['location:share_location:boolean', 'device:share_device:boolean',
                              'expenses:share_expenses:boolean', 'mood:share_mood:boolean',
                              'cycle:share_cycle:boolean', 'hiddenCategories:hidden_categories:text[]']
    when 'place' then array['name:name:text', 'icon:icon:text', 'lat:lat:double precision', 'lng:lng:double precision',
                            'radiusM:radius_m:integer', 'notifyArrive:notify_arrive:boolean', 'notifyLeave:notify_leave:boolean']
    when 'expense' then array['amount:amount:numeric', 'merchant:merchant:text', 'category:category:text',
                              'source:source:text', 'occurredAt:occurred_at:timestamptz', 'visibility:visibility:text',
                              'revealOn:reveal_on:date', 'guessable:guessable:boolean', 'dedupeKey:dedupe_key:text']
    when 'anniversary' then array['title:title:text', 'date:date:date', 'kind:kind:text', 'repeat:repeat:text',
                                  'calendar:calendar:text', 'remindDays:remind_days:smallint[]']
    when 'event' then array['title:title:text', 'startsAt:starts_at:timestamptz', 'endsAt:ends_at:timestamptz',
                            'allDay:all_day:boolean', 'placeId:place_id:uuid', 'locationText:location_text:text',
                            'note:note:text', 'remindMinutes:remind_minutes:smallint[]']
    when 'cycle_settings' then array['cycleLength:cycle_length:smallint', 'periodLength:period_length:smallint',
                                     'lutealLength:luteal_length:smallint', 'partnerCanEdit:partner_can_edit:boolean',
                                     'careReminders:care_reminders:boolean']
    when 'period' then array['startDate:start_date:date', 'endDate:end_date:date']
  end
$$;
create or replace function public.app_me(jsonb default '{}') returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_uid     uuid := auth.uid();
  v_couple  uuid;
  v_partner uuid;
begin
  if v_uid is null then raise exception 'not_authenticated'; end if;
  v_couple := couple_of(v_uid);
  if v_couple is not null then v_partner := partner_of(v_uid); end if;
  return jsonb_build_object(
    'user', coalesce(camel((select to_jsonb(p) from (select id, display_name, avatar_url, birthday, info
                                                     from profiles where id = v_uid) p)), '{}'::jsonb)
            || jsonb_build_object('email', (select u.email from auth.users u where u.id = v_uid)),
    'couple', camel((select to_jsonb(c) from (select id, together_since, created_at from couples where id = v_couple) c)),
    'partner', camel((select to_jsonb(p) from (select id, display_name, avatar_url, birthday, info
                                               from profiles where id = v_partner) p)),
    'mySharing', camel((select to_jsonb(s) from sharing_settings s where s.user_id = v_uid)),
    'partnerSharing', camel((select to_jsonb(s) from sharing_settings s where s.user_id = v_partner)),
    'partnerOnline', coalesce((select d.updated_at > now() - interval '10 minutes'
                               from device_status d where d.user_id = v_partner), false));
end $$;
create or replace function public.app_update_profile(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
declare
  v_set text := (select sets from body_fields($1, api_fields('profile')));
  v_row jsonb;
begin
  if v_set is null then raise exception 'nothing_to_update'; end if;
  execute format('update profiles set %s where id = auth.uid() returning jsonb_build_object(
                    ''id'', id, ''display_name'', display_name, ''avatar_url'', avatar_url, ''birthday'', birthday,
                    ''info'', info)', v_set)
    into v_row using $1;
  return camel(v_row);
end $$;
create table if not exists public.partner_notes (
  id          uuid primary key default gen_random_uuid(),
  owner_id    uuid not null default auth.uid() references auth.users(id) on delete cascade,
  about_user  uuid,
  body        text not null check (char_length(body) between 1 and 2000),
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now()
);
alter table public.partner_notes drop constraint if exists partner_notes_about_user_fkey;
create index if not exists partner_notes_owner on public.partner_notes (owner_id, created_at desc);
create table if not exists public.day_entries (
  id          uuid primary key default gen_random_uuid(),
  couple_id   uuid not null references public.couples(id) on delete cascade,
  user_id     uuid not null default auth.uid() references auth.users(id) on delete cascade,
  day         date not null check (day between '1900-01-01' and '2200-12-31'),
  body        text not null default '' check (char_length(body) <= 5000),
  media       jsonb not null default '[]' check (jsonb_typeof(media) = 'array' and jsonb_array_length(media) <= 12),
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now(),
  check (body <> '' or jsonb_array_length(media) > 0)
);
create index if not exists day_entries_couple_day on public.day_entries (couple_id, day);
create table if not exists public.memos (
  id          uuid primary key default gen_random_uuid(),
  user_id     uuid not null default auth.uid() references auth.users(id) on delete cascade,
  couple_id   uuid references public.couples(id) on delete set null,
  title       text not null default '' check (char_length(title) <= 60),
  body        text not null default '' check (char_length(body) <= 5000),
  media       jsonb not null default '[]' check (jsonb_typeof(media) = 'array' and jsonb_array_length(media) <= 12),
  shared      boolean not null default true,
  pinned      boolean not null default false,
  color       text not null default 'pink' check (color in ('pink', 'yellow', 'mint', 'sky', 'lavender', 'peach')),
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now()
);
create index if not exists memos_user on public.memos (user_id);
create index if not exists memos_couple on public.memos (couple_id) where shared;
create or replace function public.media_valid(p_media jsonb, p_folder text) returns boolean
language sql immutable parallel safe set search_path = public as $$
  select case
    when p_media is null or jsonb_typeof(p_media) <> 'array' then false
    else not exists (
      select 1 from jsonb_array_elements(p_media) e
      where not coalesce(jsonb_typeof(e) = 'object'
                         and jsonb_typeof(e->'path') = 'string'
                         and starts_with(e->>'path', p_folder)
                         and substr(e->>'path', length(p_folder) + 1) ~ '^[A-Za-z0-9][A-Za-z0-9._-]{0,99}$'
                         and e->>'kind' in ('photo', 'voice')
                         and octet_length(e::text) <= 1000, false))
  end
$$;
create or replace function public.media_summary(p_media jsonb) returns text
language sql immutable parallel safe set search_path = public as $$
  select case
    when exists (select 1 from jsonb_array_elements(p_media) e where e->>'kind' = 'photo') then '📷 新增了照片'
    when exists (select 1 from jsonb_array_elements(p_media) e where e->>'kind' = 'voice') then '🎙️ 錄了一段語音'
    else '' end
$$;
create or replace function public.tg_media_valid() returns trigger
language plpgsql security definer set search_path = public as $$
declare
  v_row    jsonb := to_jsonb(new);
  v_folder text := case when tg_table_name = 'memos' and not (v_row->>'shared')::boolean
                        then 'u/' || (v_row->>'user_id') || '/'
                        else 'c/' || (v_row->>'couple_id') || '/' end;
begin
  if not media_valid(new.media, v_folder) then raise exception 'invalid_media'; end if;
  return new;
end $$;
create or replace trigger day_entry_media before insert or update of media on public.day_entries
  for each row execute function public.tg_media_valid();
create or replace trigger memo_media before insert or update of media, shared, couple_id on public.memos
  for each row when (new.couple_id is not null or not new.shared) execute function public.tg_media_valid();
create or replace function public.tg_day_entry_inserted() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  perform enqueue_notification(partner_of(new.user_id), 'diary',
    display_name_of(new.user_id) || ' 記錄了 ' || to_char(new.day, 'FMMM/FMDD') || ' 的生活',
    coalesce(nullif(left(btrim(new.body), 40), ''), nullif(media_summary(new.media), ''), '打開看看吧'),
    jsonb_build_object('day', new.day));
  return new;
end $$;
create or replace trigger day_entry_inserted after insert on public.day_entries
  for each row execute function public.tg_day_entry_inserted();
create or replace trigger realtime_day_entries after insert or update or delete on public.day_entries
  for each row execute function public.tg_changed();
create or replace function public.tg_memo_inserted() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if new.shared and new.couple_id is not null then
    perform enqueue_notification(partner_of(new.user_id), 'memo',
      display_name_of(new.user_id) || case when tg_op = 'INSERT' then ' 新增了共同備忘錄' else ' 分享了一則備忘錄' end,
      coalesce(nullif(new.title, ''), nullif(left(btrim(new.body), 40), ''), nullif(media_summary(new.media), ''), '打開看看吧'),
      jsonb_build_object('id', new.id));
  end if;
  return new;
end $$;
create or replace trigger memo_inserted after insert on public.memos
  for each row execute function public.tg_memo_inserted();
create or replace trigger memo_shared after update of shared, couple_id on public.memos
  for each row when (new.shared and new.couple_id is not null and not (old.shared and old.couple_id is not distinct from new.couple_id))
  execute function public.tg_memo_inserted();
create or replace function public.tg_changed_memo() returns trigger
language plpgsql security definer set search_path = public as $$
declare
  v_row        jsonb := to_jsonb(case when tg_op = 'DELETE' then old else new end);
  v_old        jsonb := case when tg_op = 'UPDATE' then to_jsonb(old) end;
  v_user       uuid := (v_row->>'user_id')::uuid;
  v_couple     uuid := case when (v_row->>'shared')::boolean then (v_row->>'couple_id')::uuid end;
  v_old_couple uuid := case when (v_old->>'shared')::boolean then (v_old->>'couple_id')::uuid end;
begin
  insert into realtime_events (user_id, kind, table_name, op, by_user)
  select t.uid, 'changed', tg_table_name, lower(tg_op), coalesce(auth.uid(), v_user)
  from (
    select v_user as uid
    union
    select m.user_id from couple_members m
    where m.left_at is null and m.couple_id in (v_couple, v_old_couple)
  ) t
  where exists (select 1 from auth.users u where u.id = t.uid);
  return null;
end $$;
create or replace trigger realtime_memos after insert or update or delete on public.memos
  for each row execute function public.tg_changed_memo();
alter table public.partner_notes enable row level security;
alter table public.day_entries   enable row level security;
alter table public.memos         enable row level security;
drop policy if exists "partner_notes: owner only" on public.partner_notes;
create policy "partner_notes: owner only" on public.partner_notes for all
  using (owner_id = auth.uid()) with check (owner_id = auth.uid());
drop policy if exists "day_entries: couple read" on public.day_entries;
drop policy if exists "day_entries: own insert" on public.day_entries;
drop policy if exists "day_entries: own update" on public.day_entries;
drop policy if exists "day_entries: own delete" on public.day_entries;
create policy "day_entries: couple read" on public.day_entries for select using (couple_id = public.my_couple_id());
create policy "day_entries: own insert" on public.day_entries for insert with check (
  user_id = auth.uid() and couple_id = public.my_couple_id());
create policy "day_entries: own update" on public.day_entries for update
  using (user_id = auth.uid() and couple_id = public.my_couple_id())
  with check (user_id = auth.uid() and couple_id = public.my_couple_id());
create policy "day_entries: own delete" on public.day_entries for delete using (
  user_id = auth.uid() and couple_id = public.my_couple_id());
drop policy if exists "memos: own or shared read" on public.memos;
drop policy if exists "memos: own insert" on public.memos;
drop policy if exists "memos: own or shared update" on public.memos;
drop policy if exists "memos: creator delete" on public.memos;
create policy "memos: own or shared read" on public.memos for select using (
  user_id = auth.uid() or (shared and couple_id is not null and couple_id = public.my_couple_id()));
create policy "memos: own insert" on public.memos for insert with check (
  user_id = auth.uid() and (not shared or (couple_id is not null and couple_id = public.my_couple_id())));
create policy "memos: own or shared update" on public.memos for update
  using (user_id = auth.uid() or (shared and couple_id is not null and couple_id = public.my_couple_id()))
  with check ((user_id = auth.uid() and not shared)
              or (shared and couple_id is not null and couple_id = public.my_couple_id()));
create policy "memos: creator delete" on public.memos for delete using (user_id = auth.uid());
revoke all on public.partner_notes, public.day_entries, public.memos from anon, authenticated;
grant select, insert, delete on public.partner_notes, public.day_entries, public.memos to authenticated;
grant update (body, updated_at) on public.partner_notes to authenticated;
grant update (day, body, media, updated_at) on public.day_entries to authenticated;
grant update (couple_id, title, body, media, shared, pinned, color, updated_at) on public.memos to authenticated;
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('media', 'media', false, 10485760,
        array['image/jpeg', 'image/png', 'image/webp', 'audio/mp4', 'audio/m4a', 'audio/x-m4a', 'audio/aac', 'audio/mpeg'])
on conflict (id) do update set public = false, file_size_limit = excluded.file_size_limit,
                               allowed_mime_types = excluded.allowed_mime_types;
drop policy if exists "xlk media: couple or own folder read" on storage.objects;
drop policy if exists "xlk media: couple or own folder upload" on storage.objects;
drop policy if exists "xlk media: uploader delete" on storage.objects;
create policy "xlk media: couple or own folder read" on storage.objects for select to authenticated using (
  bucket_id = 'media'
  and ((storage.foldername(name))[1] = 'c' and (storage.foldername(name))[2] = public.my_couple_id()::text
       or (storage.foldername(name))[1] = 'u' and (storage.foldername(name))[2] = auth.uid()::text));
create policy "xlk media: couple or own folder upload" on storage.objects for insert to authenticated with check (
  bucket_id = 'media'
  and name ~ '^[cu]/[0-9a-f-]{36}/[A-Za-z0-9][A-Za-z0-9._-]{0,99}$'
  and ((storage.foldername(name))[1] = 'c' and (storage.foldername(name))[2] = public.my_couple_id()::text
       or (storage.foldername(name))[1] = 'u' and (storage.foldername(name))[2] = auth.uid()::text));
create policy "xlk media: uploader delete" on storage.objects for delete to authenticated using (
  bucket_id = 'media' and owner_id = auth.uid()::text);
alter table public.notification_prefs drop constraint if exists notification_prefs_kind_check,
  add constraint notification_prefs_kind_check check (kind in ('pairing', 'place', 'mood', 'comfort', 'battery_low', 'guess',
    'event', 'anniversary', 'cycle_care', 'sharing_changed', 'diary', 'memo')) not valid;
create or replace function public.notif_kinds() returns text[]
language sql immutable parallel safe set search_path = public as $$
  select array['pairing', 'place', 'mood', 'comfort', 'battery_low', 'guess', 'event', 'anniversary', 'cycle_care', 'sharing_changed',
               'diary', 'memo']
$$;
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 2)
$$;
create or replace function public.app_notes(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select camel_rows((select jsonb_agg(to_jsonb(n) - 'owner_id' order by n.created_at desc) from partner_notes n
                     where n.owner_id = auth.uid() and (n.about_user is null or n.about_user = partner_id())))
$$;
create or replace function public.app_save_note(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
declare v_row jsonb;
begin
  if nullif($1->>'id', '') is null then
    insert into partner_notes as t (about_user, body) values (partner_id(), $1->>'body') returning to_jsonb(t) into v_row;
  else
    update partner_notes t set body = $1->>'body', updated_at = now()
    where t.id = ($1->>'id')::uuid and t.owner_id = auth.uid() returning to_jsonb(t) into v_row;
    if v_row is null then raise exception 'not_found'; end if;
  end if;
  return camel(v_row - 'owner_id');
end $$;
create or replace function public.app_delete_note(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
begin
  delete from partner_notes where id = ($1->>'id')::uuid and owner_id = auth.uid();
  if not found then raise exception 'not_found'; end if;
  return jsonb_build_object('ok', true);
end $$;
create or replace function public.app_day_entries(jsonb default '{}') returns jsonb
language plpgsql stable set search_path = public set timezone to 'UTC' as $$
declare
  v_from date;
  v_to   date;
begin
  begin
    v_from := coalesce(nullif($1->>'from', '')::date, current_date - 62);
    v_to := coalesce(nullif($1->>'to', '')::date, current_date + 31);
  exception when data_exception then
    raise exception 'invalid_range';
  end;
  return camel_rows((select jsonb_agg(to_jsonb(d) - 'couple_id' order by d.day, d.created_at) from day_entries d
                     where d.couple_id = my_couple_id() and d.day between v_from and v_to));
end $$;
create or replace function public.app_save_day_entry(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
declare
  v_couple uuid := my_couple_id();
  v_media  jsonb := nullif($1->'media', 'null');
  v_row    jsonb;
begin
  if v_couple is null then raise exception 'not_paired'; end if;
  if nullif($1->>'id', '') is null then
    insert into day_entries as t (couple_id, day, body, media)
    values (v_couple, ($1->>'day')::date, coalesce($1->>'body', ''), coalesce(v_media, '[]'))
    returning to_jsonb(t) into v_row;
  else
    update day_entries t set day = coalesce(($1->>'day')::date, t.day), body = coalesce($1->>'body', t.body),
                             media = coalesce(v_media, t.media), updated_at = now()
    where t.id = ($1->>'id')::uuid and t.user_id = auth.uid() and t.couple_id = v_couple
    returning to_jsonb(t) into v_row;
    if v_row is null then raise exception 'not_found'; end if;
  end if;
  return camel(v_row - 'couple_id');
end $$;
create or replace function public.app_delete_day_entry(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
begin
  delete from day_entries where id = ($1->>'id')::uuid and user_id = auth.uid();
  if not found then raise exception 'not_found'; end if;
  return jsonb_build_object('ok', true);
end $$;
create or replace function public.app_memos(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select camel_rows((select jsonb_agg((to_jsonb(m) - 'couple_id')
                                      || jsonb_build_object('shared', coalesce(m.shared and m.couple_id = my_couple_id(), false))
                                      order by m.pinned desc, m.updated_at desc) from memos m
                     where m.user_id = auth.uid() or (m.shared and m.couple_id = my_couple_id())))
$$;
create or replace function public.app_save_memo(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
declare
  v_couple uuid := my_couple_id();
  v_media  jsonb := nullif($1->'media', 'null');
  v_memo   memos;
  v_was    boolean;
  v_shared boolean;
  v_row    jsonb;
begin
  if nullif($1->>'id', '') is null then
    insert into memos as t (couple_id, title, body, media, shared, pinned, color)
    values (v_couple, coalesce($1->>'title', ''), coalesce($1->>'body', ''), coalesce(v_media, '[]'),
            coalesce(($1->>'shared')::boolean, true) and v_couple is not null,
            coalesce(($1->>'pinned')::boolean, false), coalesce(nullif($1->>'color', ''), 'pink'))
    returning to_jsonb(t) into v_row;
    return camel(v_row - 'couple_id');
  end if;
  select * into v_memo from memos where id = ($1->>'id')::uuid;
  if not found then raise exception 'not_found'; end if;
  if v_memo.user_id = auth.uid() then
    v_was := coalesce(v_memo.shared and v_memo.couple_id = v_couple, false);
    v_shared := coalesce(($1->>'shared')::boolean, v_was) and v_couple is not null;
    v_media := coalesce(v_media, v_memo.media);
    if v_memo.shared and not v_was then
      v_media := coalesce((select jsonb_agg(e.value order by e.i) from jsonb_array_elements(v_media) with ordinality as e(value, i)
                           where not coalesce(e.value->>'path' like 'c/%'
                                              and not starts_with(e.value->>'path', 'c/' || coalesce(v_couple::text, '') || '/'), false)),
                          '[]');
    end if;
    update memos t set title = coalesce($1->>'title', t.title), body = coalesce($1->>'body', t.body),
                       media = v_media, shared = v_shared,
                       couple_id = case when v_shared then v_couple else t.couple_id end,
                       pinned = coalesce(($1->>'pinned')::boolean, t.pinned),
                       color = coalesce(nullif($1->>'color', ''), t.color), updated_at = now()
    where t.id = v_memo.id
    returning to_jsonb(t) into v_row;
  else
    update memos t set title = coalesce($1->>'title', t.title), body = coalesce($1->>'body', t.body),
                       media = coalesce(v_media, t.media), pinned = coalesce(($1->>'pinned')::boolean, t.pinned),
                       color = coalesce(nullif($1->>'color', ''), t.color), updated_at = now()
    where t.id = v_memo.id
    returning to_jsonb(t) into v_row;
  end if;
  if v_row is null then raise exception 'not_found'; end if;
  return camel(v_row - 'couple_id');
end $$;
create or replace function public.app_delete_memo(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
begin
  delete from memos where id = ($1->>'id')::uuid and user_id = auth.uid();
  if not found then raise exception 'not_found' using detail = '只有建立備忘錄的人可以刪除'; end if;
  return jsonb_build_object('ok', true);
end $$;
revoke all on function public.media_valid(jsonb, text), public.media_summary(jsonb), public.tg_media_valid(),
  public.tg_day_entry_inserted(), public.tg_memo_inserted(), public.tg_changed_memo()
  from public, anon, authenticated;
revoke all on function public.app_notes(jsonb), public.app_save_note(jsonb), public.app_delete_note(jsonb),
  public.app_day_entries(jsonb), public.app_save_day_entry(jsonb), public.app_delete_day_entry(jsonb),
  public.app_memos(jsonb), public.app_save_memo(jsonb), public.app_delete_memo(jsonb)
  from public, anon;
grant execute on function public.app_notes(jsonb), public.app_save_note(jsonb), public.app_delete_note(jsonb),
  public.app_day_entries(jsonb), public.app_save_day_entry(jsonb), public.app_delete_day_entry(jsonb),
  public.app_memos(jsonb), public.app_save_memo(jsonb), public.app_delete_memo(jsonb)
  to authenticated;
notify pgrst, 'reload schema';alter table public.device_status add column if not exists device_name text check (char_length(device_name) <= 60);
alter table public.device_status add column if not exists carrier text check (char_length(carrier) <= 60);
create or replace function public.app_report_device(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
begin
  insert into device_status (user_id, battery_level, is_charging, network, network_label, notifications_silenced,
                             steps_today, last_active_at, device_model, device_name, carrier, updated_at)
  values (auth.uid(), ($1->>'batteryLevel')::numeric::smallint, ($1->>'isCharging')::boolean, $1->>'network',
          $1->>'networkLabel', ($1->>'notificationsSilenced')::boolean, ($1->>'stepsToday')::numeric::integer,
          nullif($1->>'lastActiveAt', '')::timestamptz, $1->>'deviceModel',
          left(nullif(btrim($1->>'deviceName'), ''), 60), left(nullif(btrim($1->>'carrier'), ''), 60), now())
  on conflict (user_id) do update set
    battery_level = excluded.battery_level, is_charging = excluded.is_charging, network = excluded.network,
    network_label = excluded.network_label, notifications_silenced = excluded.notifications_silenced,
    steps_today = excluded.steps_today, last_active_at = coalesce(excluded.last_active_at, device_status.last_active_at),
    device_model = excluded.device_model, device_name = excluded.device_name, carrier = excluded.carrier, updated_at = now();
  return jsonb_build_object('ok', true);
end $$;
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 3)
$$;do $$
begin
  if not exists (select 1 from information_schema.columns
                 where table_schema = 'public' and table_name = 'comforts' and column_name = 'sticker') then
    update public.comforts set read_at = now() where read_at is null and created_at < now() - interval '1 day';
  end if;
end $$;
alter table public.moods add column if not exists sticker text check (sticker ~ '^[A-Za-z0-9]{1,64}$');
alter table public.comforts add column if not exists sticker text check (sticker ~ '^[A-Za-z0-9]{1,64}$');
alter table public.couples add column if not exists giphy_key text check (giphy_key ~ '^[A-Za-z0-9_-]{16,128}$');
grant insert (sticker) on public.comforts to authenticated;
grant update (giphy_key) on public.couples to authenticated;
create or replace function public.app_post_mood(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
declare v_row jsonb;
begin
  insert into moods as t (mood, note, sticker) values ($1->>'mood', nullif($1->>'note', ''), nullif(btrim($1->>'sticker'), ''))
  returning to_jsonb(t) into v_row;
  return camel(v_row);
end $$;
create or replace function public.app_send_comfort(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
declare v_row jsonb;
begin
  insert into comforts as t (couple_id, receiver_id, kind, message, sticker)
  values (my_couple_id(), partner_id(), $1->>'kind', nullif($1->>'message', ''), nullif(btrim($1->>'sticker'), ''))
  returning to_jsonb(t) into v_row;
  return camel(v_row);
end $$;
create or replace function public.app_read_comfort(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
begin
  if truthy($1->'all') then
    update comforts set read_at = now() where receiver_id = auth.uid() and read_at is null;
  else
    update comforts set read_at = now() where id = ($1->>'id')::bigint and read_at is null;
  end if;
  return jsonb_build_object('ok', true);
end $$;
create or replace function public.tg_mood_inserted() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if not shares(new.user_id, 'mood') then return new; end if;
  perform log_activity(couple_of(new.user_id), new.user_id, 'mood',
    jsonb_build_object('mood', new.mood, 'note', new.note, 'sticker', new.sticker));
  perform enqueue_notification(partner_of(new.user_id), 'mood',
    display_name_of(new.user_id) || ' 現在覺得' || mood_label(new.mood),
    case when new.mood in ('tired', 'anxious', 'sad', 'angry', 'sick')
         then coalesce(new.note || '。', '') || '要不要安撫一下？'
         else coalesce(nullif(new.note, ''), case when new.sticker is not null then '附上一張貼圖 ✨' end, '') end,
    jsonb_build_object('mood', new.mood, 'sticker', new.sticker));
  return new;
end $$;
create or replace function public.tg_comfort_inserted() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  perform log_activity(new.couple_id, new.sender_id, 'comfort',
    jsonb_build_object('kind', new.kind, 'message', new.message, 'sticker', new.sticker));
  perform enqueue_notification(new.receiver_id, 'comfort',
    display_name_of(new.sender_id) || ' ' || comfort_text(new.kind),
    coalesce(new.message, case when new.sticker is not null then '傳了一張貼圖給你，點開看看 👀' else '點開回應一下吧' end),
    jsonb_build_object('comfort_id', new.id, 'sticker', new.sticker));
  return new;
end $$;
create or replace function public.app_me(jsonb default '{}') returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_uid     uuid := auth.uid();
  v_couple  uuid;
  v_partner uuid;
begin
  if v_uid is null then raise exception 'not_authenticated'; end if;
  v_couple := couple_of(v_uid);
  if v_couple is not null then v_partner := partner_of(v_uid); end if;
  return jsonb_build_object(
    'user', coalesce(camel((select to_jsonb(p) from (select id, display_name, avatar_url, birthday, info
                                                     from profiles where id = v_uid) p)), '{}'::jsonb)
            || jsonb_build_object('email', (select u.email from auth.users u where u.id = v_uid)),
    'couple', camel((select to_jsonb(c) from (select id, together_since, created_at, giphy_key from couples where id = v_couple) c)),
    'partner', camel((select to_jsonb(p) from (select id, display_name, avatar_url, birthday, info
                                               from profiles where id = v_partner) p)),
    'mySharing', camel((select to_jsonb(s) from sharing_settings s where s.user_id = v_uid)),
    'partnerSharing', camel((select to_jsonb(s) from sharing_settings s where s.user_id = v_partner)),
    'partnerOnline', coalesce((select d.updated_at > now() - interval '10 minutes'
                               from device_status d where d.user_id = v_partner), false));
end $$;
create or replace function public.app_set_giphy_key(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
declare v_row jsonb;
begin
  update couples set giphy_key = nullif(btrim($1->>'key'), '') where id = my_couple_id()
  returning jsonb_build_object('id', id, 'together_since', together_since, 'created_at', created_at, 'giphy_key', giphy_key)
  into v_row;
  if v_row is null then raise exception 'not_paired'; end if;
  return camel(v_row);
end $$;
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 4)
$$;
revoke all on function public.app_set_giphy_key(jsonb) from public, anon;
grant execute on function public.app_set_giphy_key(jsonb) to authenticated;
notify pgrst, 'reload schema';alter table public.moods drop constraint if exists moods_mood_check, add constraint moods_mood_check check (mood in (
  'happy', 'sweet', 'excited', 'laugh', 'calm', 'relaxed',
  'missyou', 'shy', 'sleepy', 'hungry', 'bored', 'busy',
  'tired', 'anxious', 'stressed', 'wronged', 'sad', 'angry', 'jealous', 'lonely', 'sick')) not valid;
alter table public.comforts drop constraint if exists comforts_kind_check, add constraint comforts_kind_check check (kind in (
  'hug', 'pat', 'here', 'cheer', 'support', 'treat',
  'kiss', 'love', 'missyou', 'flower', 'morning', 'night',
  'water', 'meal', 'rest', 'custom')) not valid;
create or replace function public.mood_label(p_mood text) returns text
language sql immutable as $$
  select case p_mood
    when 'happy' then '開心' when 'sweet' then '甜蜜' when 'excited' then '興奮' when 'laugh' then '好好笑'
    when 'calm' then '平靜' when 'relaxed' then '放鬆'
    when 'missyou' then '想你' when 'shy' then '害羞' when 'sleepy' then '想睡' when 'hungry' then '肚子餓'
    when 'bored' then '無聊' when 'busy' then '忙翻了'
    when 'tired' then '好累' when 'anxious' then '焦慮' when 'stressed' then '壓力大' when 'wronged' then '委屈'
    when 'sad' then '難過' when 'angry' then '生氣' when 'jealous' then '吃醋' when 'lonely' then '寂寞'
    when 'sick' then '不舒服' else p_mood end
$$;
create or replace function public.comfort_text(p_kind text) returns text
language sql immutable as $$
  select case p_kind
    when 'hug' then '給了你一個大大的抱抱' when 'pat' then '摸摸你的頭，說辛苦了'
    when 'here' then '說：我在，想聊隨時找我' when 'cheer' then '幫你加油打氣'
    when 'support' then '說永遠站在你這邊' when 'treat' then '說等等請你喝一杯'
    when 'kiss' then '親了你一下' when 'love' then '說愛你'
    when 'missyou' then '說好想你' when 'flower' then '送你一束花'
    when 'morning' then '跟你說早安' when 'night' then '跟你說晚安，好夢'
    when 'water' then '提醒你記得多喝水' when 'meal' then '問你吃飯了沒'
    when 'rest' then '叫你早點休息'
    else '傳了悄悄話給你' end
$$;
create or replace function public.tg_mood_inserted() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if not shares(new.user_id, 'mood') then return new; end if;
  perform log_activity(couple_of(new.user_id), new.user_id, 'mood',
    jsonb_build_object('mood', new.mood, 'note', new.note, 'sticker', new.sticker));
  perform enqueue_notification(partner_of(new.user_id), 'mood',
    display_name_of(new.user_id) || ' 現在覺得' || mood_label(new.mood),
    case when new.mood in ('tired', 'anxious', 'stressed', 'wronged', 'sad', 'angry', 'jealous', 'lonely', 'sick')
         then coalesce(new.note || '。', '') || '要不要安撫一下？'
         else coalesce(nullif(new.note, ''), case when new.sticker is not null then '附上一張貼圖 ✨' end, '') end,
    jsonb_build_object('mood', new.mood, 'sticker', new.sticker));
  return new;
end $$;
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 5)
$$;
notify pgrst, 'reload schema';alter table public.comforts drop constraint if exists comforts_kind_check, add constraint comforts_kind_check check (kind in (
  'hug', 'pat', 'here', 'cheer', 'support', 'treat', 'listen', 'holdhand', 'proud',
  'kiss', 'love', 'missyou', 'flower', 'morning', 'night', 'heart', 'cuddle', 'date',
  'water', 'meal', 'rest', 'warm', 'gethome', 'safe',
  'joke', 'silly', 'kitty', 'dessert', 'gift', 'custom')) not valid;
create or replace function public.comfort_text(p_kind text) returns text
language sql immutable as $$
  select case p_kind
    when 'hug' then '給了你一個大大的抱抱' when 'pat' then '摸摸你的頭，說辛苦了'
    when 'here' then '說：我在，想聊隨時找我' when 'cheer' then '幫你加油打氣'
    when 'support' then '說永遠站在你這邊' when 'treat' then '說等等請你喝一杯'
    when 'listen' then '說想聽你說說今天' when 'holdhand' then '牽起你的手'
    when 'proud' then '說你是最棒的'
    when 'kiss' then '親了你一下' when 'love' then '說愛你'
    when 'missyou' then '說好想你' when 'flower' then '送你一束花'
    when 'morning' then '跟你說早安' when 'night' then '跟你說晚安，好夢'
    when 'heart' then '對你比了一個愛心' when 'cuddle' then '蹭蹭你撒嬌'
    when 'date' then '說想跟你約會'
    when 'water' then '提醒你記得多喝水' when 'meal' then '問你吃飯了沒'
    when 'rest' then '叫你早點休息' when 'warm' then '提醒你穿暖一點'
    when 'gethome' then '問你到家了沒' when 'safe' then '叫你路上小心'
    when 'joke' then '講了一個冷笑話給你' when 'silly' then '對你扮了一個鬼臉'
    when 'kitty' then '送你一隻可愛的小貓' when 'dessert' then '說要請你吃甜點'
    when 'gift' then '說準備了小禮物給你'
    else '傳了悄悄話給你' end
$$;
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 6)
$$;
notify pgrst, 'reload schema';create table if not exists public.pets (
  couple_id    uuid primary key references public.couples(id) on delete cascade,
  name         text not null default '咪咪' check (char_length(name) between 1 and 12),
  coat         text not null default 'orange' check (coat in ('orange', 'gray', 'white', 'black', 'calico', 'tuxedo')),
  fullness     double precision not null default 80 check (fullness between 0 and 100),
  happiness    double precision not null default 80 check (happiness between 0 and 100),
  cleanliness  double precision not null default 100 check (cleanliness between 0 and 100),
  xp           integer not null default 0 check (xp >= 0),
  streak       integer not null default 0 check (streak >= 0),
  last_fed_on  date,
  bonus_on     date,
  reminded_on  date,
  adopted_by   uuid references auth.users(id) on delete set null,
  adopted_at   timestamptz not null default now(),
  updated_at   timestamptz not null default now()
);
create table if not exists public.pet_events (
  id          bigint generated always as identity primary key,
  couple_id   uuid not null references public.couples(id) on delete cascade,
  user_id     uuid references auth.users(id) on delete set null,
  action      text not null check (action in ('adopt', 'feed', 'play', 'pet', 'bath', 'brush', 'bonus', 'streak', 'grow', 'rename')),
  item        text check (char_length(item) <= 20),
  xp          integer not null default 0,
  created_at  timestamptz not null default now()
);
create index if not exists pet_events_couple_time on public.pet_events (couple_id, created_at desc);
alter table public.pets enable row level security;
alter table public.pet_events enable row level security;
drop policy if exists "pets: couple read" on public.pets;
create policy "pets: couple read" on public.pets for select using (couple_id = public.my_couple_id());
drop policy if exists "pet_events: couple read" on public.pet_events;
create policy "pet_events: couple read" on public.pet_events for select using (couple_id = public.my_couple_id());
revoke all on public.pets, public.pet_events from anon, authenticated;
grant select on public.pets, public.pet_events to authenticated;
drop trigger if exists realtime_pets on public.pets;
create trigger realtime_pets after insert or update or delete on public.pets
  for each row execute function public.tg_changed();
alter table public.notification_prefs drop constraint if exists notification_prefs_kind_check,
  add constraint notification_prefs_kind_check check (kind in ('pairing', 'place', 'mood', 'comfort', 'battery_low', 'guess',
    'event', 'anniversary', 'cycle_care', 'sharing_changed', 'diary', 'memo', 'pet')) not valid;
create or replace function public.notif_kinds() returns text[]
language sql immutable parallel safe set search_path = public as $$
  select array['pairing', 'place', 'mood', 'comfort', 'battery_low', 'guess', 'event', 'anniversary', 'cycle_care', 'sharing_changed',
               'diary', 'memo', 'pet']
$$;
create or replace function public.pet_at(p public.pets, p_at timestamptz) returns public.pets
language plpgsql immutable set search_path = public as $$
declare
  h      double precision := greatest(0, extract(epoch from (p_at - p.updated_at)) / 3600.0);
  hungry double precision;
begin
  if h = 0 then return p; end if;
  hungry := greatest(0, h - greatest(0, (p.fullness - 20) / 3.0));
  p.fullness := greatest(0, p.fullness - 3.0 * h);
  p.happiness := greatest(0, p.happiness - 2.0 * h - 1.0 * hungry);
  p.cleanliness := greatest(0, p.cleanliness - 1.2 * h);
  p.updated_at := p_at;
  return p;
end $$;
create or replace function public.pet_stage(p_xp integer) returns text
language sql immutable parallel safe as $$
  select case when p_xp >= 2000 then '大胖貓' when p_xp >= 1000 then '成貓' when p_xp >= 400 then '少年貓'
              when p_xp >= 100 then '幼貓' else '小奶貓' end
$$;
create or replace function public.pet_zone() returns text
language sql stable security definer set search_path = public as $$
  select coalesce((select timezone from app_config), 'Asia/Taipei')
$$;
create or replace function public.pet_today() returns date
language sql stable security definer set search_path = public as $$
  select (now() at time zone pet_zone())::date
$$;
create or replace function public.pet_today_counts(p_couple uuid) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'feeds',  count(*) filter (where e.action = 'feed'),
    'plays',  count(*) filter (where e.action = 'play'),
    'pets',   count(*) filter (where e.action = 'pet'),
    'treats', count(*) filter (where e.action = 'feed' and e.item = 'fish'))
  from pet_events e
  where e.couple_id = p_couple
    and (e.created_at at time zone pet_zone())::date = pet_today()
$$;
create or replace function public.pet_payload(p_couple uuid) returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  p pets;
begin
  select * into p from pets where couple_id = p_couple;
  if not found then
    return jsonb_build_object('pet', null, 'today', pet_today_counts(p_couple), 'events', '[]'::jsonb);
  end if;
  p := pet_at(p, now());
  return jsonb_build_object(
    'pet', camel(to_jsonb(p) - 'couple_id' - 'reminded_on'),
    'today', pet_today_counts(p_couple),
    'events', camel_rows((select jsonb_agg(to_jsonb(e) - 'couple_id' order by e.created_at desc, e.id desc)
                          from (select * from pet_events where couple_id = p_couple order by created_at desc, id desc limit 30) e)));
end $$;
create or replace function public.app_pet(jsonb default '{}') returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_couple uuid := couple_of(auth.uid());
begin
  if v_couple is null then raise exception 'not_paired'; end if;
  return pet_payload(v_couple);
end $$;
create or replace function public.app_adopt_pet(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_me     uuid := auth.uid();
  v_couple uuid := couple_of(auth.uid());
  v_name   text := btrim(coalesce($1->>'name', ''));
  v_coat   text := coalesce(nullif($1->>'coat', ''), 'orange');
begin
  if v_me is null then raise exception 'not_authenticated'; end if;
  if v_couple is null then raise exception 'not_paired'; end if;
  if v_name = '' then v_name := '咪咪'; end if;
  if char_length(v_name) > 12 or v_coat not in ('orange', 'gray', 'white', 'black', 'calico', 'tuxedo') then
    raise exception 'invalid_input';
  end if;
  insert into pets (couple_id, name, coat, adopted_by) values (v_couple, v_name, v_coat, v_me)
  on conflict (couple_id) do nothing;
  if not found then raise exception 'pet_exists' using detail = '你們已經有一隻貓咪了'; end if;
  insert into pet_events (couple_id, user_id, action, item) values (v_couple, v_me, 'adopt', v_coat);
  perform enqueue_notification(partner_of(v_me), 'pet', display_name_of(v_me) || ' 領養了一隻小貓 🐱',
    '牠叫「' || v_name || '」，快來跟牠打招呼', jsonb_build_object('pet', true));
  return pet_payload(v_couple);
end $$;
create or replace function public.app_rename_pet(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_couple uuid := couple_of(auth.uid());
  v_name   text := btrim(coalesce($1->>'name', ''));
begin
  if v_couple is null then raise exception 'not_paired'; end if;
  if v_name = '' or char_length(v_name) > 12 then raise exception 'invalid_input'; end if;
  update pets set name = v_name where couple_id = v_couple;
  if not found then raise exception 'not_found'; end if;
  insert into pet_events (couple_id, user_id, action, item) values (v_couple, auth.uid(), 'rename', left(v_name, 20));
  return pet_payload(v_couple);
end $$;
create or replace function public.app_pet_action(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_me     uuid := auth.uid();
  v_couple uuid := couple_of(auth.uid());
  v_action text := $1->>'action';
  v_item   text := nullif($1->>'item', '');
  v_today  date;
  t        jsonb;
  p        pets;
  v_before text;
  v_xp     integer;
  v_df double precision := 0; v_dh double precision := 0; v_dc double precision := 0;
  v_bonus  boolean := false;
  v_sbonus boolean := false;
  v_feeds integer; v_plays integer; v_pets integer; v_treats integer;
  v_done_before boolean;
  v_food   text;
begin
  if v_me is null then raise exception 'not_authenticated'; end if;
  if v_couple is null then raise exception 'not_paired'; end if;
  select * into p from pets where couple_id = v_couple for update;
  if not found then raise exception 'not_found' using detail = '還沒有領養貓咪'; end if;
  p := pet_at(p, now());
  v_today := pet_today();
  t := pet_today_counts(v_couple);
  v_feeds := (t->>'feeds')::integer; v_plays := (t->>'plays')::integer;
  v_pets := (t->>'pets')::integer; v_treats := (t->>'treats')::integer;
  v_done_before := v_feeds > 0 and v_plays > 0 and v_pets >= 3;
  v_before := pet_stage(p.xp);
  if v_action = 'feed' then
    if v_item not in ('kibble', 'can', 'fish') or v_item is null then raise exception 'invalid_input'; end if;
    if p.fullness >= 95 then raise exception 'pet_full' using detail = '牠吃不下了，晚點再餵'; end if;
    if v_item = 'fish' and v_treats >= 3 then raise exception 'pet_treats' using detail = '小魚乾今天給太多了，明天再給'; end if;
    select x.df, x.dh, x.xp into v_df, v_dh, v_xp
    from (values ('kibble', 30, 2, 8), ('can', 45, 8, 12), ('fish', 10, 15, 6)) as x(k, df, dh, xp) where x.k = v_item;
    if p.fullness >= 70 then v_xp := 0; end if;
    v_feeds := v_feeds + 1;
    if v_item = 'fish' then v_treats := v_treats + 1; end if;
    if p.last_fed_on is distinct from v_today then
      p.streak := case when p.last_fed_on = v_today - 1 then p.streak + 1 else 1 end;
      v_sbonus := p.streak % 7 = 0;
      p.last_fed_on := v_today;
    end if;
  elsif v_action = 'play' then
    if v_item not in ('wand', 'laser', 'yarn') or v_item is null then raise exception 'invalid_input'; end if;
    if p.fullness < 15 then raise exception 'pet_hungry' using detail = '牠肚子太餓了，先餵牠吃點東西'; end if;
    select x.df, x.dh, x.dc, x.xp into v_df, v_dh, v_dc, v_xp
    from (values ('wand', -6, 20, -4, 10), ('laser', -8, 25, -2, 10), ('yarn', -4, 15, -6, 8)) as x(k, df, dh, dc, xp) where x.k = v_item;
    if p.happiness >= 85 then v_xp := 0; end if;
    v_plays := v_plays + 1;
  elsif v_action = 'pet' then
    v_item := null;
    v_xp := case when v_pets < 15 then 2 else 0 end;
    v_dh := 4;
    v_pets := v_pets + 1;
  elsif v_action = 'bath' then
    v_item := null;
    if p.cleanliness >= 90 then raise exception 'pet_clean' using detail = '牠已經很乾淨了'; end if;
    v_xp := case when p.cleanliness < 60 then 15 else 0 end;
    v_dc := 100 - p.cleanliness;
    v_dh := -10;
  elsif v_action = 'brush' then
    v_item := null;
    if p.cleanliness >= 98 then raise exception 'pet_clean' using detail = '牠已經很乾淨了'; end if;
    v_xp := case when p.cleanliness < 85 then 6 else 0 end;
    v_dc := 25;
    v_dh := 6;
  else
    raise exception 'invalid_input';
  end if;
  p.fullness := least(100, greatest(0, p.fullness + v_df));
  p.happiness := least(100, greatest(0, p.happiness + v_dh));
  p.cleanliness := least(100, greatest(0, p.cleanliness + v_dc));
  insert into pet_events (couple_id, user_id, action, item, xp) values (v_couple, v_me, v_action, v_item, v_xp);
  if not v_done_before and v_feeds > 0 and v_plays > 0 and v_pets >= 3 and p.bonus_on is distinct from v_today then
    v_bonus := true;
    p.bonus_on := v_today;
    insert into pet_events (couple_id, user_id, action, xp) values (v_couple, v_me, 'bonus', 20);
  end if;
  if v_sbonus then
    insert into pet_events (couple_id, user_id, action, item, xp) values (v_couple, v_me, 'streak', p.streak::text, 30);
  end if;
  p.xp := p.xp + v_xp + case when v_bonus then 20 else 0 end + case when v_sbonus then 30 else 0 end;
  update pets set fullness = p.fullness, happiness = p.happiness, cleanliness = p.cleanliness, xp = p.xp,
    streak = p.streak, last_fed_on = p.last_fed_on, bonus_on = p.bonus_on, updated_at = p.updated_at
  where couple_id = v_couple;
  if v_action = 'feed' and v_item <> 'fish' then
    v_food := case v_item when 'kibble' then '乾乾 🥣' else '罐罐 🥫' end;
    perform enqueue_notification(partner_of(v_me), 'pet', display_name_of(v_me) || ' 餵 ' || p.name || ' 吃了' || v_food,
      p.name || ' 吃得飽飽的 😋', jsonb_build_object('pet', true));
  elsif v_action = 'bath' then
    perform enqueue_notification(partner_of(v_me), 'pet', display_name_of(v_me) || ' 幫 ' || p.name || ' 洗了澡 🛁',
      p.name || ' 香噴噴的，雖然有點不高興', jsonb_build_object('pet', true));
  end if;
  if pet_stage(p.xp) <> v_before then
    insert into pet_events (couple_id, user_id, action, item) values (v_couple, v_me, 'grow', pet_stage(p.xp));
    perform enqueue_notification(m.user_id, 'pet', p.name || ' 長大了！🎉', '現在是' || pet_stage(p.xp) || '了，謝謝你們的照顧',
      jsonb_build_object('pet', true))
    from couple_members m where m.couple_id = v_couple and m.left_at is null;
  end if;
  return pet_payload(v_couple) || jsonb_build_object('result', jsonb_build_object(
    'xp', v_xp + case when v_bonus then 20 else 0 end + case when v_sbonus then 30 else 0 end,
    'bonus', v_bonus, 'streakBonus', v_sbonus,
    'grewTo', case when pet_stage(p.xp) <> v_before then pet_stage(p.xp) end));
end $$;
create or replace function public.app_job_pet_reminders(p_today date) returns integer
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_sent integer := 0;
  r      record;
begin
  for r in
    select x.couple_id, x.name from (
      select p.couple_id, p.name, (pet_at(p, now())).fullness as fullness, p.last_fed_on, p.reminded_on
      from pets p
    ) x
    where x.last_fed_on is distinct from p_today and x.fullness < 35 and x.reminded_on is distinct from p_today
  loop
    update pets set reminded_on = p_today where couple_id = r.couple_id;
    perform enqueue_notification(m.user_id, 'pet', r.name || ' 肚子餓了 🥺', '今天還沒有人餵牠，快來餵牠吃飯吧',
      jsonb_build_object('pet', true))
    from couple_members m where m.couple_id = r.couple_id and m.left_at is null;
    v_sent := v_sent + 1;
  end loop;
  return v_sent;
end $$;
create or replace function public.app_job_pet(p_today date, p_force boolean default false) returns integer
language plpgsql set search_path = public as $$
begin
  if coalesce(p_force, false) then
    update pets set reminded_on = null where reminded_on = p_today;
  end if;
  return app_job_pet_reminders(p_today);
end $$;
do $$
begin
  if exists (select 1 from pg_extension where extname = 'pg_cron') then
    if exists (select 1 from cron.job where jobname = 'xlk-pet') then
      perform cron.unschedule('xlk-pet');
    end if;
    perform cron.schedule('xlk-pet', '*/10 * * * *', $cron$
      select public.app_job_pet((now() at time zone c.timezone)::date)
      from public.app_config c
      where extract(hour from now() at time zone c.timezone) >= 20
    $cron$);
  end if;
end $$;
revoke all on function public.pet_at(public.pets, timestamptz), public.pet_stage(integer), public.pet_zone(), public.pet_today(),
  public.pet_today_counts(uuid), public.pet_payload(uuid), public.app_job_pet_reminders(date), public.app_job_pet(date, boolean)
  from public, anon, authenticated;
revoke all on function public.app_pet(jsonb), public.app_adopt_pet(jsonb), public.app_rename_pet(jsonb), public.app_pet_action(jsonb)
  from public, anon;
grant execute on function public.app_pet(jsonb), public.app_adopt_pet(jsonb), public.app_rename_pet(jsonb), public.app_pet_action(jsonb)
  to authenticated;
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 7)
$$;
notify pgrst, 'reload schema';alter table public.device_status add column if not exists battery_temp numeric(4, 1) check (battery_temp between -40 and 100);
alter table public.device_status add column if not exists thermal smallint check (thermal between 0 and 6);
create or replace function public.app_report_device(jsonb default '{}') returns jsonb
language plpgsql set search_path = public set timezone to 'UTC' as $$
declare
  v_temp    numeric := case when jsonb_typeof($1->'batteryTemp') = 'number' then ($1->>'batteryTemp')::numeric end;
  v_thermal numeric := case when jsonb_typeof($1->'thermal') = 'number' then ($1->>'thermal')::numeric end;
begin
  if v_temp not between -40 and 100 then v_temp := null; end if;
  if v_thermal not between 0 and 6 then v_thermal := null; end if;
  insert into device_status (user_id, battery_level, is_charging, network, network_label, notifications_silenced,
                             steps_today, last_active_at, device_model, device_name, carrier, battery_temp, thermal, updated_at)
  values (auth.uid(), ($1->>'batteryLevel')::numeric::smallint, ($1->>'isCharging')::boolean, $1->>'network',
          $1->>'networkLabel', ($1->>'notificationsSilenced')::boolean, ($1->>'stepsToday')::numeric::integer,
          nullif($1->>'lastActiveAt', '')::timestamptz, $1->>'deviceModel',
          left(nullif(btrim($1->>'deviceName'), ''), 60), left(nullif(btrim($1->>'carrier'), ''), 60),
          round(v_temp, 1), v_thermal::smallint, now())
  on conflict (user_id) do update set
    battery_level = excluded.battery_level, is_charging = excluded.is_charging, network = excluded.network,
    network_label = excluded.network_label, notifications_silenced = excluded.notifications_silenced,
    steps_today = excluded.steps_today, last_active_at = coalesce(excluded.last_active_at, device_status.last_active_at),
    device_model = excluded.device_model, device_name = excluded.device_name, carrier = excluded.carrier,
    battery_temp = excluded.battery_temp, thermal = excluded.thermal, updated_at = now();
  return jsonb_build_object('ok', true);
end $$;
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 8)
$$;
notify pgrst, 'reload schema';create or replace function public.pet_coats() returns text[]
language sql immutable parallel safe as $$
  select array['orange', 'gray', 'white', 'black', 'calico', 'tuxedo',
               'tabby', 'gingerwhite', 'cow', 'tortie', 'silver', 'british', 'fold', 'siamese', 'ragdoll']
$$;
alter table public.pets drop constraint if exists pets_coat_check,
  add constraint pets_coat_check check (coat = any (public.pet_coats())) not valid;
alter table public.pet_events drop constraint if exists pet_events_action_check,
  add constraint pet_events_action_check check (action in ('adopt', 'feed', 'play', 'pet', 'bath', 'brush', 'bonus', 'streak', 'grow',
    'rename', 'coat')) not valid;
create or replace function public.app_adopt_pet(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_me     uuid := auth.uid();
  v_couple uuid := couple_of(auth.uid());
  v_name   text := btrim(coalesce($1->>'name', ''));
  v_coat   text := coalesce(nullif($1->>'coat', ''), 'orange');
begin
  if v_me is null then raise exception 'not_authenticated'; end if;
  if v_couple is null then raise exception 'not_paired'; end if;
  if v_name = '' then v_name := '咪咪'; end if;
  if char_length(v_name) > 12 or not (v_coat = any (pet_coats())) then
    raise exception 'invalid_input';
  end if;
  insert into pets (couple_id, name, coat, adopted_by) values (v_couple, v_name, v_coat, v_me)
  on conflict (couple_id) do nothing;
  if not found then raise exception 'pet_exists' using detail = '你們已經有一隻貓咪了'; end if;
  insert into pet_events (couple_id, user_id, action, item) values (v_couple, v_me, 'adopt', v_coat);
  perform enqueue_notification(partner_of(v_me), 'pet', display_name_of(v_me) || ' 領養了一隻小貓 🐱',
    '牠叫「' || v_name || '」，快來跟牠打招呼', jsonb_build_object('pet', true));
  return pet_payload(v_couple);
end $$;
create or replace function public.app_update_pet(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_me     uuid := auth.uid();
  v_couple uuid := couple_of(auth.uid());
  v_name   text := btrim($1->>'name');
  v_coat   text := nullif($1->>'coat', '');
  p        pets;
begin
  if v_me is null then raise exception 'not_authenticated'; end if;
  if v_couple is null then raise exception 'not_paired'; end if;
  if (v_name is not null and (v_name = '' or char_length(v_name) > 12)) or (v_coat is not null and not (v_coat = any (pet_coats()))) then
    raise exception 'invalid_input';
  end if;
  select * into p from pets where couple_id = v_couple for update;
  if not found then raise exception 'not_found' using detail = '還沒有領養貓咪'; end if;
  if v_name is not null and v_name <> p.name then
    update pets set name = v_name where couple_id = v_couple;
    insert into pet_events (couple_id, user_id, action, item) values (v_couple, v_me, 'rename', left(v_name, 20));
  end if;
  if v_coat is not null and v_coat <> p.coat then
    update pets set coat = v_coat where couple_id = v_couple;
    insert into pet_events (couple_id, user_id, action, item) values (v_couple, v_me, 'coat', v_coat);
  end if;
  return pet_payload(v_couple);
end $$;
revoke all on function public.pet_coats() from public, anon, authenticated;
revoke all on function public.app_adopt_pet(jsonb), public.app_update_pet(jsonb) from public, anon;
grant execute on function public.app_adopt_pet(jsonb), public.app_update_pet(jsonb) to authenticated;
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 9)
$$;
notify pgrst, 'reload schema';create or replace function public.dog_breeds() returns text[]
language sql immutable parallel safe as $$
  select array['shiba', 'dachshund', 'corgi', 'golden', 'labrador', 'pomeranian', 'poodle', 'frenchie', 'husky',
               'formosan', 'chihuahua', 'border', 'maltese', 'schnauzer', 'beagle']
$$;
alter table public.pets add column if not exists species text not null default 'cat';
alter table public.pets add column if not exists coat2 text;
alter table public.pet_events add column if not exists species text not null default 'cat';
create index if not exists pet_events_couple_species_time on public.pet_events (couple_id, species, created_at desc);
do $$
declare
  v_name text;
begin
  select conname into v_name from pg_constraint
  where conrelid = 'public.pets'::regclass and contype = 'p' and array_length(conkey, 1) = 1;
  if v_name is not null then
    execute format('alter table public.pets drop constraint %I', v_name);
    alter table public.pets add constraint pets_pkey primary key (couple_id, species);
  end if;
end $$;
alter table public.pets drop constraint if exists pets_species_check,
  add constraint pets_species_check check (species in ('cat', 'dog')) not valid;
alter table public.pet_events drop constraint if exists pet_events_species_check,
  add constraint pet_events_species_check check (species in ('cat', 'dog')) not valid;
alter table public.pets drop constraint if exists pets_coat_check,
  add constraint pets_coat_check check (
    (species = 'cat' and coat = any (public.pet_coats()) and coat2 is null)
    or (species = 'dog' and coat = any (public.dog_breeds())
        and (coat2 is null or (coat2 = any (public.dog_breeds()) and coat2 <> coat)))
  ) not valid;
drop function if exists public.pet_stage(integer);
drop function if exists public.pet_today_counts(uuid);
drop function if exists public.pet_payload(uuid);
create or replace function public.pet_species(p jsonb) returns text
language plpgsql immutable as $$
declare
  v text := coalesce(nullif(p->>'species', ''), 'cat');
begin
  if v not in ('cat', 'dog') then raise exception 'invalid_input'; end if;
  return v;
end $$;
create or replace function public.pet_stage(p_xp integer, p_species text) returns text
language sql immutable parallel safe as $$
  select case when p_species = 'dog' then
    case when p_xp >= 2000 then '大胖狗' when p_xp >= 1000 then '成犬' when p_xp >= 400 then '少年犬'
         when p_xp >= 100 then '幼犬' else '小奶狗' end
  else
    case when p_xp >= 2000 then '大胖貓' when p_xp >= 1000 then '成貓' when p_xp >= 400 then '少年貓'
         when p_xp >= 100 then '幼貓' else '小奶貓' end
  end
$$;
create or replace function public.pet_breed_text(p_coat text, p_coat2 text) returns text
language sql immutable parallel safe as $$
  select p_coat || coalesce('+' || p_coat2, '')
$$;
create or replace function public.pet_breed_ok(p_species text, p_coat text, p_coat2 text) returns boolean
language sql immutable parallel safe as $$
  select case p_species
    when 'cat' then p_coat = any (pet_coats()) and p_coat2 is null
    when 'dog' then p_coat = any (dog_breeds()) and (p_coat2 is null or (p_coat2 = any (dog_breeds()) and p_coat2 <> p_coat))
    else false end
$$;
create or replace function public.pet_today_counts(p_couple uuid, p_species text) returns jsonb
language sql stable security definer set search_path = public as $$
  select jsonb_build_object(
    'feeds',  count(*) filter (where e.action = 'feed'),
    'plays',  count(*) filter (where e.action = 'play'),
    'pets',   count(*) filter (where e.action = 'pet'),
    'treats', count(*) filter (where e.action = 'feed' and e.item in ('fish', 'jerky')))
  from pet_events e
  where e.couple_id = p_couple and e.species = p_species
    and (e.created_at at time zone pet_zone())::date = pet_today()
$$;
create or replace function public.pet_payload(p_couple uuid, p_species text) returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  p pets;
begin
  select * into p from pets where couple_id = p_couple and species = p_species;
  if not found then
    return jsonb_build_object('pet', null, 'species', p_species, 'today', pet_today_counts(p_couple, p_species), 'events', '[]'::jsonb);
  end if;
  p := pet_at(p, now());
  return jsonb_build_object(
    'pet', camel(to_jsonb(p) - 'couple_id' - 'reminded_on'),
    'species', p_species,
    'today', pet_today_counts(p_couple, p_species),
    'events', camel_rows((select jsonb_agg(to_jsonb(e) - 'couple_id' order by e.created_at desc, e.id desc)
                          from (select * from pet_events where couple_id = p_couple and species = p_species
                                order by created_at desc, id desc limit 30) e)));
end $$;
create or replace function public.app_pet(jsonb default '{}') returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_couple uuid := couple_of(auth.uid());
begin
  if v_couple is null then raise exception 'not_paired'; end if;
  return pet_payload(v_couple, pet_species($1));
end $$;
create or replace function public.app_pets(jsonb default '{}') returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_couple uuid := couple_of(auth.uid());
begin
  if v_couple is null then raise exception 'not_paired'; end if;
  return jsonb_build_object('cat', pet_payload(v_couple, 'cat'), 'dog', pet_payload(v_couple, 'dog'));
end $$;
create or replace function public.app_adopt_pet(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_me      uuid := auth.uid();
  v_couple  uuid := couple_of(auth.uid());
  v_species text := pet_species($1);
  v_dog     boolean := v_species = 'dog';
  v_name    text := btrim(coalesce($1->>'name', ''));
  v_coat    text := coalesce(nullif($1->>'coat', ''), case when v_dog then 'shiba' else 'orange' end);
  v_coat2   text := nullif($1->>'coat2', '');
begin
  if v_me is null then raise exception 'not_authenticated'; end if;
  if v_couple is null then raise exception 'not_paired'; end if;
  if v_name = '' then v_name := case when v_dog then '豆豆' else '咪咪' end; end if;
  if char_length(v_name) > 12 or not pet_breed_ok(v_species, v_coat, v_coat2) then
    raise exception 'invalid_input';
  end if;
  insert into pets (couple_id, species, name, coat, coat2, adopted_by) values (v_couple, v_species, v_name, v_coat, v_coat2, v_me)
  on conflict (couple_id, species) do nothing;
  if not found then
    raise exception 'pet_exists' using detail = case when v_dog then '你們已經有一隻狗狗了' else '你們已經有一隻貓咪了' end;
  end if;
  insert into pet_events (couple_id, species, user_id, action, item) values (v_couple, v_species, v_me, 'adopt', pet_breed_text(v_coat, v_coat2));
  perform enqueue_notification(partner_of(v_me), 'pet',
    display_name_of(v_me) || case when v_dog then ' 領養了一隻小狗 🐶' else ' 領養了一隻小貓 🐱' end,
    '牠叫「' || v_name || '」，快來跟牠打招呼', jsonb_build_object('pet', true, 'species', v_species));
  return pet_payload(v_couple, v_species);
end $$;
create or replace function public.app_rename_pet(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_couple  uuid := couple_of(auth.uid());
  v_species text := pet_species($1);
  v_name    text := btrim(coalesce($1->>'name', ''));
begin
  if v_couple is null then raise exception 'not_paired'; end if;
  if v_name = '' or char_length(v_name) > 12 then raise exception 'invalid_input'; end if;
  update pets set name = v_name where couple_id = v_couple and species = v_species;
  if not found then raise exception 'not_found'; end if;
  insert into pet_events (couple_id, species, user_id, action, item) values (v_couple, v_species, auth.uid(), 'rename', left(v_name, 20));
  return pet_payload(v_couple, v_species);
end $$;
create or replace function public.app_update_pet(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_me      uuid := auth.uid();
  v_couple  uuid := couple_of(auth.uid());
  v_species text := pet_species($1);
  v_name    text := btrim($1->>'name');
  v_coat    text;
  v_coat2   text;
  p         pets;
begin
  if v_me is null then raise exception 'not_authenticated'; end if;
  if v_couple is null then raise exception 'not_paired'; end if;
  if v_name is not null and (v_name = '' or char_length(v_name) > 12) then raise exception 'invalid_input'; end if;
  select * into p from pets where couple_id = v_couple and species = v_species for update;
  if not found then
    raise exception 'not_found' using detail = case when v_species = 'dog' then '還沒有領養狗狗' else '還沒有領養貓咪' end;
  end if;
  v_coat := coalesce(nullif($1->>'coat', ''), p.coat);
  v_coat2 := case when $1 ? 'coat2' then nullif($1->>'coat2', '') else p.coat2 end;
  if not pet_breed_ok(v_species, v_coat, v_coat2) then raise exception 'invalid_input'; end if;
  if v_name is not null and v_name <> p.name then
    update pets set name = v_name where couple_id = v_couple and species = v_species;
    insert into pet_events (couple_id, species, user_id, action, item) values (v_couple, v_species, v_me, 'rename', left(v_name, 20));
  end if;
  if v_coat <> p.coat or v_coat2 is distinct from p.coat2 then
    update pets set coat = v_coat, coat2 = v_coat2 where couple_id = v_couple and species = v_species;
    insert into pet_events (couple_id, species, user_id, action, item) values (v_couple, v_species, v_me, 'coat', pet_breed_text(v_coat, v_coat2));
  end if;
  return pet_payload(v_couple, v_species);
end $$;
create or replace function public.app_pet_action(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_me      uuid := auth.uid();
  v_couple  uuid := couple_of(auth.uid());
  v_species text := pet_species($1);
  v_dog     boolean := v_species = 'dog';
  v_action  text := $1->>'action';
  v_item    text := nullif($1->>'item', '');
  v_today   date;
  t         jsonb;
  p         pets;
  v_before  text;
  v_after   text;
  v_xp      integer;
  v_df double precision := 0; v_dh double precision := 0; v_dc double precision := 0;
  v_bonus   boolean := false;
  v_sbonus  boolean := false;
  v_feeds integer; v_plays integer; v_pets integer; v_treats integer;
  v_done_before boolean;
  v_food    text;
  v_treat   text := case when v_dog then 'jerky' else 'fish' end;
begin
  if v_me is null then raise exception 'not_authenticated'; end if;
  if v_couple is null then raise exception 'not_paired'; end if;
  select * into p from pets where couple_id = v_couple and species = v_species for update;
  if not found then
    raise exception 'not_found' using detail = case when v_dog then '還沒有領養狗狗' else '還沒有領養貓咪' end;
  end if;
  p := pet_at(p, now());
  v_today := pet_today();
  t := pet_today_counts(v_couple, v_species);
  v_feeds := (t->>'feeds')::integer; v_plays := (t->>'plays')::integer;
  v_pets := (t->>'pets')::integer; v_treats := (t->>'treats')::integer;
  v_done_before := v_feeds > 0 and v_plays > 0 and v_pets >= 3;
  v_before := pet_stage(p.xp, v_species);
  if v_action = 'feed' then
    if v_item is null or not (v_item = any (array['kibble', 'can', v_treat])) then raise exception 'invalid_input'; end if;
    if p.fullness >= 95 then raise exception 'pet_full' using detail = '牠吃不下了，晚點再餵'; end if;
    if v_item = v_treat and v_treats >= 3 then
      raise exception 'pet_treats' using detail = case when v_dog then '肉乾今天給太多了，明天再給' else '小魚乾今天給太多了，明天再給' end;
    end if;
    select x.df, x.dh, x.xp into v_df, v_dh, v_xp
    from (values ('kibble', 30, 2, 8), ('can', 45, 8, 12), ('fish', 10, 15, 6), ('jerky', 10, 15, 6)) as x(k, df, dh, xp) where x.k = v_item;
    if p.fullness >= 70 then v_xp := 0; end if;
    v_feeds := v_feeds + 1;
    if v_item = v_treat then v_treats := v_treats + 1; end if;
    if p.last_fed_on is distinct from v_today then
      p.streak := case when p.last_fed_on = v_today - 1 then p.streak + 1 else 1 end;
      v_sbonus := p.streak % 7 = 0;
      p.last_fed_on := v_today;
    end if;
  elsif v_action = 'play' then
    if v_item is null or not (v_item = any (case when v_dog then array['ball', 'frisbee', 'walk'] else array['wand', 'laser', 'yarn'] end)) then
      raise exception 'invalid_input';
    end if;
    if p.fullness < 15 then raise exception 'pet_hungry' using detail = '牠肚子太餓了，先餵牠吃點東西'; end if;
    select x.df, x.dh, x.dc, x.xp into v_df, v_dh, v_dc, v_xp
    from (values ('wand', -6, 20, -4, 10), ('laser', -8, 25, -2, 10), ('yarn', -4, 15, -6, 8),
                 ('ball', -6, 20, -4, 10), ('frisbee', -8, 25, -2, 10), ('walk', -4, 15, -6, 8)) as x(k, df, dh, dc, xp) where x.k = v_item;
    if p.happiness >= 85 then v_xp := 0; end if;
    v_plays := v_plays + 1;
  elsif v_action = 'pet' then
    v_item := null;
    v_xp := case when v_pets < 15 then 2 else 0 end;
    v_dh := 4;
    v_pets := v_pets + 1;
  elsif v_action = 'bath' then
    v_item := null;
    if p.cleanliness >= 90 then raise exception 'pet_clean' using detail = '牠已經很乾淨了'; end if;
    v_xp := case when p.cleanliness < 60 then 15 else 0 end;
    v_dc := 100 - p.cleanliness;
    v_dh := -10;
  elsif v_action = 'brush' then
    v_item := null;
    if p.cleanliness >= 98 then raise exception 'pet_clean' using detail = '牠已經很乾淨了'; end if;
    v_xp := case when p.cleanliness < 85 then 6 else 0 end;
    v_dc := 25;
    v_dh := 6;
  else
    raise exception 'invalid_input';
  end if;
  p.fullness := least(100, greatest(0, p.fullness + v_df));
  p.happiness := least(100, greatest(0, p.happiness + v_dh));
  p.cleanliness := least(100, greatest(0, p.cleanliness + v_dc));
  insert into pet_events (couple_id, species, user_id, action, item, xp) values (v_couple, v_species, v_me, v_action, v_item, v_xp);
  if not v_done_before and v_feeds > 0 and v_plays > 0 and v_pets >= 3 and p.bonus_on is distinct from v_today then
    v_bonus := true;
    p.bonus_on := v_today;
    insert into pet_events (couple_id, species, user_id, action, xp) values (v_couple, v_species, v_me, 'bonus', 20);
  end if;
  if v_sbonus then
    insert into pet_events (couple_id, species, user_id, action, item, xp) values (v_couple, v_species, v_me, 'streak', p.streak::text, 30);
  end if;
  p.xp := p.xp + v_xp + case when v_bonus then 20 else 0 end + case when v_sbonus then 30 else 0 end;
  update pets set fullness = p.fullness, happiness = p.happiness, cleanliness = p.cleanliness, xp = p.xp,
    streak = p.streak, last_fed_on = p.last_fed_on, bonus_on = p.bonus_on, updated_at = p.updated_at
  where couple_id = v_couple and species = v_species;
  if v_action = 'feed' and v_item <> v_treat then
    v_food := case v_item when 'kibble' then '乾乾 🥣' else '罐罐 🥫' end;
    perform enqueue_notification(partner_of(v_me), 'pet', display_name_of(v_me) || ' 餵 ' || p.name || ' 吃了' || v_food,
      p.name || ' 吃得飽飽的 😋', jsonb_build_object('pet', true, 'species', v_species));
  elsif v_action = 'bath' then
    perform enqueue_notification(partner_of(v_me), 'pet', display_name_of(v_me) || ' 幫 ' || p.name || ' 洗了澡 🛁',
      p.name || ' 香噴噴的，雖然有點不高興', jsonb_build_object('pet', true, 'species', v_species));
  end if;
  v_after := pet_stage(p.xp, v_species);
  if v_after <> v_before then
    insert into pet_events (couple_id, species, user_id, action, item) values (v_couple, v_species, v_me, 'grow', v_after);
    perform enqueue_notification(m.user_id, 'pet', p.name || ' 長大了！🎉', '現在是' || v_after || '了，謝謝你們的照顧',
      jsonb_build_object('pet', true, 'species', v_species))
    from couple_members m where m.couple_id = v_couple and m.left_at is null;
  end if;
  return pet_payload(v_couple, v_species) || jsonb_build_object('result', jsonb_build_object(
    'xp', v_xp + case when v_bonus then 20 else 0 end + case when v_sbonus then 30 else 0 end,
    'bonus', v_bonus, 'streakBonus', v_sbonus,
    'grewTo', case when v_after <> v_before then v_after end));
end $$;
create or replace function public.app_job_pet_reminders(p_today date) returns integer
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_sent integer := 0;
  r      record;
begin
  for r in
    select x.couple_id, x.species, x.name from (
      select p.couple_id, p.species, p.name, (pet_at(p, now())).fullness as fullness, p.last_fed_on, p.reminded_on
      from pets p
    ) x
    where x.last_fed_on is distinct from p_today and x.fullness < 35 and x.reminded_on is distinct from p_today
  loop
    update pets set reminded_on = p_today where couple_id = r.couple_id and species = r.species;
    perform enqueue_notification(m.user_id, 'pet', r.name || ' 肚子餓了 🥺', '今天還沒有人餵牠，快來餵牠吃飯吧',
      jsonb_build_object('pet', true, 'species', r.species))
    from couple_members m where m.couple_id = r.couple_id and m.left_at is null;
    v_sent := v_sent + 1;
  end loop;
  return v_sent;
end $$;
revoke all on function public.dog_breeds(), public.pet_species(jsonb), public.pet_stage(integer, text), public.pet_breed_text(text, text),
  public.pet_breed_ok(text, text, text), public.pet_today_counts(uuid, text), public.pet_payload(uuid, text)
  from public, anon, authenticated;
revoke all on function public.app_pets(jsonb) from public, anon;
grant execute on function public.app_pets(jsonb) to authenticated;
notify pgrst, 'reload schema';create table if not exists public.calorie_goals (
  user_id     uuid not null references auth.users(id) on delete cascade,
  from_day    date not null,
  kcal        integer not null check (kcal between 800 and 5000),
  updated_at  timestamptz not null default now(),
  primary key (user_id, from_day)
);
create table if not exists public.calorie_items (
  id          bigint generated always as identity primary key,
  user_id     uuid not null references auth.users(id) on delete cascade,
  day         date not null,
  meal        text not null check (meal in ('breakfast', 'lunch', 'dinner', 'snack')),
  name        text not null check (char_length(name) between 1 and 30),
  kcal        integer not null check (kcal between 1 and 5000),
  created_at  timestamptz not null default now()
);
create index if not exists calorie_items_user_day on public.calorie_items (user_id, day);
alter table public.calorie_goals enable row level security;
alter table public.calorie_items enable row level security;
revoke all on public.calorie_goals, public.calorie_items from anon, authenticated;
drop trigger if exists realtime_calorie_items on public.calorie_items;
create trigger realtime_calorie_items after insert or update or delete on public.calorie_items
  for each row execute function public.tg_changed();
drop trigger if exists realtime_calorie_goals on public.calorie_goals;
create trigger realtime_calorie_goals after insert or update or delete on public.calorie_goals
  for each row execute function public.tg_changed();
create or replace function public.calorie_people() returns uuid[]
language sql stable security definer set search_path = public as $$
  select array_remove(array[auth.uid(), partner_of(auth.uid())], null)
$$;
create or replace function public.calorie_day(p jsonb) returns date
language plpgsql stable security definer set search_path = public as $$
declare
  v_day date;
begin
  begin
    v_day := (p->>'day')::date;
  exception when others then
    raise exception 'invalid_input';
  end;
  if v_day is null or v_day < pet_today() - 400 or v_day > pet_today() + 7 then raise exception 'invalid_input'; end if;
  return v_day;
end $$;
create or replace function public.calorie_goal_rows() returns jsonb
language sql stable security definer set search_path = public set timezone to 'UTC' as $$
  select coalesce(camel_rows((select jsonb_agg(to_jsonb(g) - 'updated_at' order by g.user_id, g.from_day)
                              from calorie_goals g where g.user_id = any (calorie_people()))), '[]'::jsonb)
$$;
create or replace function public.app_calories(jsonb default '{}') returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_from date;
  v_to   date;
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  begin
    v_from := ($1->>'from')::date;
    v_to := ($1->>'to')::date;
  exception when others then
    raise exception 'invalid_input';
  end;
  if v_from is null or v_to is null or v_to < v_from or v_to - v_from > 62 then raise exception 'invalid_input'; end if;
  return jsonb_build_object(
    'items', coalesce(camel_rows((select jsonb_agg(to_jsonb(i) order by i.day, i.created_at, i.id)
                                  from calorie_items i
                                  where i.user_id = any (calorie_people()) and i.day between v_from and v_to)), '[]'::jsonb),
    'goals', calorie_goal_rows());
end $$;
create or replace function public.app_add_calorie(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_me   uuid := auth.uid();
  v_day  date := calorie_day($1);
  v_meal text := $1->>'meal';
  v_name text := btrim(coalesce($1->>'name', ''));
  v_kcal integer;
  r      calorie_items;
begin
  if v_me is null then raise exception 'not_authenticated'; end if;
  begin
    v_kcal := ($1->>'kcal')::integer;
  exception when others then
    raise exception 'invalid_input';
  end;
  if v_meal is null or v_meal not in ('breakfast', 'lunch', 'dinner', 'snack') or v_name = '' or char_length(v_name) > 30
     or v_kcal is null or v_kcal not between 1 and 5000 then
    raise exception 'invalid_input';
  end if;
  if (select count(*) from calorie_items where user_id = v_me and day = v_day) >= 50 then
    raise exception 'calorie_limit' using detail = '這天記太多筆了';
  end if;
  insert into calorie_items (user_id, day, meal, name, kcal) values (v_me, v_day, v_meal, v_name, v_kcal) returning * into r;
  return camel(to_jsonb(r));
end $$;
create or replace function public.app_delete_calorie(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_id bigint;
begin
  if auth.uid() is null then raise exception 'not_authenticated'; end if;
  begin
    v_id := ($1->>'id')::bigint;
  exception when others then
    raise exception 'invalid_input';
  end;
  delete from calorie_items where id = v_id and user_id = auth.uid();
  if not found then raise exception 'not_found'; end if;
  return jsonb_build_object('ok', true);
end $$;
create or replace function public.app_set_calorie_goal(jsonb default '{}') returns jsonb
language plpgsql security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_me   uuid := auth.uid();
  v_day  date := calorie_day($1);
  v_kcal integer;
begin
  if v_me is null then raise exception 'not_authenticated'; end if;
  begin
    v_kcal := ($1->>'kcal')::integer;
  exception when others then
    raise exception 'invalid_input';
  end;
  if v_kcal is null then
    delete from calorie_goals where user_id = v_me and from_day = v_day;
  elsif v_kcal not between 800 and 5000 then
    raise exception 'invalid_input' using detail = '目標要在 800～5000 大卡之間';
  else
    insert into calorie_goals (user_id, from_day, kcal) values (v_me, v_day, v_kcal)
    on conflict (user_id, from_day) do update set kcal = excluded.kcal, updated_at = now();
  end if;
  return jsonb_build_object('goals', calorie_goal_rows());
end $$;
revoke all on function public.calorie_people(), public.calorie_day(jsonb), public.calorie_goal_rows() from public, anon, authenticated;
revoke all on function public.app_calories(jsonb), public.app_add_calorie(jsonb), public.app_delete_calorie(jsonb),
  public.app_set_calorie_goal(jsonb) from public, anon;
grant execute on function public.app_calories(jsonb), public.app_add_calorie(jsonb), public.app_delete_calorie(jsonb),
  public.app_set_calorie_goal(jsonb) to authenticated;
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 10)
$$;
notify pgrst, 'reload schema';
select '更新完成 🎉' as "小倆口";
commit;
