create table users (
    id            uuid primary key,
    email         text        not null unique,          -- always stored lower-case
    name          text        not null,
    password_hash text        not null,
    role          text        not null check (role in ('fan', 'admin')),
    created_at    timestamptz not null default now()
);

create table matches (
    id           text primary key,
    title        text        not null,
    venue        text        not null,
    home_team    text        not null,
    away_team    text        not null,
    auto_play    boolean     not null,                  -- the simulator bowls these on a timer
    last_seq     bigint      not null default 0,
    next_ball_at timestamptz not null default now(),
    -- The latest over that has started. Predictions are locked against this row.
    game         int         not null default 1,
    innings      int         not null default 1,
    over_started int         not null default 0,
    finished     boolean     not null default false     -- this game is over; the next ball starts another
);

-- One row per delivery. Every score in the app is derived by folding these rows.
create table balls (
    match_id     text        not null references matches (id),
    seq          bigint      not null,
    game         int         not null,
    innings      int         not null,
    over_no      int         not null,                  -- 1 to 20
    ball_no      int         not null,                  -- 1 to 6; a wide or no-ball does not use the number up
    striker      text        not null,
    non_striker  text        not null,
    bowler       text        not null,
    runs_bat     int         not null,
    extra        text        not null,
    extra_runs   int         not null,
    wicket       text,
    dismissed    text,
    fielder      text,
    length       text        not null,
    zone         text        not null,
    commentary   text        not null,
    commentary_by text       not null,                  -- 'ai' or 'house'
    bowled_at    timestamptz not null,
    primary key (match_id, seq)
);

create table predictions (
    id          uuid primary key,
    match_id    text        not null references matches (id),
    game        int         not null,
    innings     int         not null,
    over_no     int         not null,
    user_id     uuid        not null references users (id),
    bucket      text        not null check (bucket in ('0-5', '6-10', '11+')),
    status      text        not null default 'open' check (status in ('open', 'scored', 'void')),
    actual_runs int,
    points      int         not null default 0,
    created_at  timestamptz not null default now(),
    unique (match_id, game, innings, over_no, user_id)  -- one prediction per fan per over
);
create index predictions_by_fan on predictions (match_id, user_id);

create table chat_messages (
    id         bigint generated always as identity primary key,
    match_id   text        not null references matches (id),
    user_id    uuid        not null references users (id),
    text       text        not null,
    created_at timestamptz not null default now()
);
create index chat_recent on chat_messages (match_id, id desc);

-- Commentary lines the LLM has written, with slots such as {batter} for ball data.
create table phrases (
    id         bigint generated always as identity primary key,
    kind       text        not null,
    text       text        not null,
    created_at timestamptz not null default now(),
    unique (kind, text)
);

create table innings_summaries (
    match_id   text        not null references matches (id),
    game       int         not null,
    innings    int         not null,
    headline   text        not null,
    highlights text[]      not null,
    written_by text        not null,
    created_at timestamptz not null default now(),
    primary key (match_id, game, innings)
);

insert into matches (id, title, venue, home_team, away_team, auto_play) values
    ('demo', 'Mumbai Monsoon v Chennai Cyclones', 'Marine Drive Oval, Mumbai', 'MUM', 'CHE', true),
    ('exhibition', 'Kolkata Kites v Jaipur Jackals', 'Hooghly Ground, Kolkata', 'KOL', 'JAI', false);
