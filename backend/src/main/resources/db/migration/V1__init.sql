create table users (
  id bigserial primary key,
  email varchar(255) not null unique,
  password_hash varchar(100) not null,
  display_name varchar(100) not null,
  created_at timestamptz not null default now()
);

create table exercises (
  id bigserial primary key,
  name varchar(200) not null,
  muscle_group varchar(60),
  equipment varchar(60),
  instructions text,
  image_url varchar(500),
  is_custom boolean not null default false,
  owner_id bigint references users(id) on delete cascade,
  external_id varchar(200) unique
);
create index idx_exercises_name on exercises (lower(name));
create index idx_exercises_owner on exercises (owner_id);

create table workout_templates (
  id bigserial primary key,
  user_id bigint not null references users(id) on delete cascade,
  name varchar(120) not null,
  notes text,
  created_at timestamptz not null default now()
);
create index idx_templates_user on workout_templates (user_id);

create table template_exercises (
  id bigserial primary key,
  template_id bigint not null references workout_templates(id) on delete cascade,
  exercise_id bigint not null references exercises(id),
  position int not null,
  target_sets int,
  target_reps int
);

create table workout_sessions (
  id bigserial primary key,
  user_id bigint not null references users(id) on delete cascade,
  template_id bigint references workout_templates(id) on delete set null,
  name varchar(120) not null,
  status varchar(20) not null default 'ACTIVE',
  started_at timestamptz not null default now(),
  ended_at timestamptz
);
create index idx_sessions_user on workout_sessions (user_id, started_at desc);

create table session_exercises (
  id bigserial primary key,
  session_id bigint not null references workout_sessions(id) on delete cascade,
  exercise_id bigint not null references exercises(id),
  position int not null,
  started_at timestamptz,
  ended_at timestamptz
);

create table session_sets (
  id bigserial primary key,
  session_exercise_id bigint not null references session_exercises(id) on delete cascade,
  set_number int not null,
  reps int not null,
  weight_kg numeric(6,2) not null default 0,
  is_warmup boolean not null default false,
  completed_at timestamptz not null default now()
);
