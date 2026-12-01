-- =============================================================================
-- 小倆口 2026-11：一起養的狗狗
-- 一對情侶可以同時養一隻貓和一隻狗（pets 的主鍵換成 couple_id + species）。
-- 狗狗有 15 種品種，也可以是兩種品種的混種（coat 是主要的品種、coat2 是混到的另一種，純種是 null），例如柴犬 × 臘腸犬。
-- 規則和小貓一樣（App 的 core/Pet.kt，Android 的 PetTest 會比對）；狗狗的食物是乾乾、罐罐、肉乾（零食），
-- 陪玩是接球、飛盤、散步，數字和小貓的一一對應。
-- 每個 app_* 都多一個 species（'cat' 或 'dog'，沒給是 'cat'）：舊版 App 照樣只看得到、照顧得到小貓。
-- 包在 upgrade-v2.sql 裡：已經跑過 upgrade-v2.sql 的人再跑一次就好，可以重複執行。
-- =============================================================================

-- 狗狗的品種，和 App 的 core/Pet.kt 一樣（Android 的 PetTest 會比對）
create or replace function public.dog_breeds() returns text[]
language sql immutable parallel safe as $$
  select array['shiba', 'dachshund', 'corgi', 'golden', 'labrador', 'pomeranian', 'poodle', 'frenchie', 'husky',
               'formosan', 'chihuahua', 'border', 'maltese', 'schnauzer', 'beagle']
$$;

alter table public.pets add column if not exists species text not null default 'cat';
alter table public.pets add column if not exists coat2 text;
alter table public.pet_events add column if not exists species text not null default 'cat';
create index if not exists pet_events_couple_species_time on public.pet_events (couple_id, species, created_at desc);

-- 一對情侶一隻貓、一隻狗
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

-- not valid：已經存的資料不再檢查一次（upgrade-v2.sql 每次都從頭跑，前面的步驟換成只有貓的清單時才不會失敗）
alter table public.pets drop constraint if exists pets_species_check,
  add constraint pets_species_check check (species in ('cat', 'dog')) not valid;
alter table public.pet_events drop constraint if exists pet_events_species_check,
  add constraint pet_events_species_check check (species in ('cat', 'dog')) not valid;
-- 貓：pet_coats() 其中一種，沒有混種；狗：dog_breeds() 其中一種，混到的另一種也是（不能和主要的一樣）
alter table public.pets drop constraint if exists pets_coat_check,
  add constraint pets_coat_check check (
    (species = 'cat' and coat = any (public.pet_coats()) and coat2 is null)
    or (species = 'dog' and coat = any (public.dog_breeds())
        and (coat2 is null or (coat2 = any (public.dog_breeds()) and coat2 <> coat)))
  ) not valid;


-- -----------------------------------------------------------------------------
-- 規則（換成分貓狗的版本；舊的只有小貓的版本拿掉，不然呼叫時分不出是哪一個）
-- -----------------------------------------------------------------------------

drop function if exists public.pet_stage(integer);
drop function if exists public.pet_today_counts(uuid);
drop function if exists public.pet_payload(uuid);

-- {species}：'cat' 或 'dog'，沒給是 'cat'（舊版 App）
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

-- 品種寫進紀錄的樣子：純種是 shiba，混種是 shiba+dachshund
create or replace function public.pet_breed_text(p_coat text, p_coat2 text) returns text
language sql immutable parallel safe as $$
  select p_coat || coalesce('+' || p_coat2, '')
$$;

-- 牠是哪種動物、品種對不對
create or replace function public.pet_breed_ok(p_species text, p_coat text, p_coat2 text) returns boolean
language sql immutable parallel safe as $$
  select case p_species
    when 'cat' then p_coat = any (pet_coats()) and p_coat2 is null
    when 'dog' then p_coat = any (dog_breeds()) and (p_coat2 is null or (p_coat2 = any (dog_breeds()) and p_coat2 <> p_coat))
    else false end
$$;

-- 今天做過幾次：餵、玩、摸摸、零食（小魚乾、肉乾）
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

-- App 要的樣子：狀態算到現在、今天做過的、最近 30 筆照顧紀錄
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


-- -----------------------------------------------------------------------------
-- RPC
-- -----------------------------------------------------------------------------

-- 一隻：{species}
create or replace function public.app_pet(jsonb default '{}') returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_couple uuid := couple_of(auth.uid());
begin
  if v_couple is null then raise exception 'not_paired'; end if;
  return pet_payload(v_couple, pet_species($1));
end $$;

-- 貓和狗一次拿：{cat, dog}
create or replace function public.app_pets(jsonb default '{}') returns jsonb
language plpgsql stable security definer set search_path = public set timezone to 'UTC' as $$
declare
  v_couple uuid := couple_of(auth.uid());
begin
  if v_couple is null then raise exception 'not_paired'; end if;
  return jsonb_build_object('cat', pet_payload(v_couple, 'cat'), 'dog', pet_payload(v_couple, 'dog'));
end $$;

-- 領養：{species, name, coat, coat2}。貓、狗各一隻，已經有了就是 pet_exists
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

-- 改名字、換品種：{species, name?, coat?, coat2?}，沒給的不改（coat2 給 null 是換回純種）；有改到的才寫紀錄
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

-- 照顧一次：{species, action: feed|play|pet|bath|brush, item}。回傳 pet_payload 加上 result {xp, bonus, streakBonus, grewTo}
-- 小貓：乾乾、罐罐、小魚乾（零食）／逗貓棒、雷射筆、毛線球；狗狗：乾乾、罐罐、肉乾（零食）／接球、飛盤、散步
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

  -- 今天的任務第一次全部做完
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

  -- 對方：餵正餐（乾乾、罐罐；零食不通知）、洗澡時通知；長大了兩個人都通知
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


-- -----------------------------------------------------------------------------
-- 晚上的提醒：貓、狗各自算（每隻一天最多提醒一次）
-- -----------------------------------------------------------------------------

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


-- -----------------------------------------------------------------------------
-- 權限
-- -----------------------------------------------------------------------------

revoke all on function public.dog_breeds(), public.pet_species(jsonb), public.pet_stage(integer, text), public.pet_breed_text(text, text),
  public.pet_breed_ok(text, text, text), public.pet_today_counts(uuid, text), public.pet_payload(uuid, text)
  from public, anon, authenticated;
revoke all on function public.app_pets(jsonb) from public, anon;
grant execute on function public.app_pets(jsonb) to authenticated;

notify pgrst, 'reload schema';
