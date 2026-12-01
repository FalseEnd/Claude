-- =============================================================================
-- 小倆口 2026-11：日曆的卡路里
-- 每個人每天記吃了什麼（早餐、午餐、晚餐、點心，各幾大卡），也可以設定每天的目標。
-- 目標從設定的那天開始算，到下一次改之前都一樣（calorie_goals 一個人一天一筆，看某一天時用那天以前最近的一筆）。
-- 另一半看得到彼此記的（日曆上可以互相加油）；只能改、刪自己的。
-- 飲食建議在 App 裡算（core/Calories.kt），不用存。
-- 包在 upgrade-v2.sql 裡：已經跑過 upgrade-v2.sql 的人再跑一次就好，可以重複執行。
-- =============================================================================

create table if not exists public.calorie_goals (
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

-- 只能透過下面的 app_* 函式讀寫（對方只看得到現在的另一半的）
alter table public.calorie_goals enable row level security;
alter table public.calorie_items enable row level security;
revoke all on public.calorie_goals, public.calorie_items from anon, authenticated;

-- 兩個人的日曆都要即時更新
drop trigger if exists realtime_calorie_items on public.calorie_items;
create trigger realtime_calorie_items after insert or update or delete on public.calorie_items
  for each row execute function public.tg_changed();
drop trigger if exists realtime_calorie_goals on public.calorie_goals;
create trigger realtime_calorie_goals after insert or update or delete on public.calorie_goals
  for each row execute function public.tg_changed();

-- 自己和現在的另一半
create or replace function public.calorie_people() returns uuid[]
language sql stable security definer set search_path = public as $$
  select array_remove(array[auth.uid(), partner_of(auth.uid())], null)
$$;

-- 可以記的日子：一年多以前到一週以後（app_config 的時區）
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

-- {from, to}：兩個人這段期間記的（最多 62 天）和兩個人的目標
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

-- 記一筆：{day, meal, name, kcal}；一個人一天最多 50 筆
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

-- 刪一筆自己記的：{id}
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

-- 設定目標：{day, kcal}，從這天開始算；kcal 是 null 就拿掉這天設的（回到之前的目標）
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

-- App 用 schema 判斷資料庫有沒有更新：…9 更多貓咪；10 再加狗狗（貓狗各一隻、混種）和日曆的卡路里
create or replace function public.app_health(jsonb default '{}') returns jsonb
language sql stable set search_path = public set timezone to 'UTC' as $$
  select jsonb_build_object('ok', true, 'time', now(), 'schema', 10)
$$;

notify pgrst, 'reload schema';
