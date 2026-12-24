CREATE TABLE users (
    id            uuid PRIMARY KEY,
    email         varchar(254) NOT NULL UNIQUE,
    name          varchar(60)  NOT NULL,
    password_hash varchar(100) NOT NULL,
    role          varchar(10)  NOT NULL CHECK (role IN ('FAN','ADMIN')),
    created_at    timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE matches (
    id           varchar(40) PRIMARY KEY,
    team_a       varchar(60) NOT NULL,
    team_b       varchar(60) NOT NULL,
    game_no      int     NOT NULL DEFAULT 1,
    last_seq     bigint  NOT NULL DEFAULT 0,
    last_ball_at timestamptz,
    paused       boolean NOT NULL DEFAULT false
);

CREATE TABLE innings (
    id            bigserial PRIMARY KEY,
    match_id      varchar(40) NOT NULL REFERENCES matches(id),
    game_no       int NOT NULL,
    number        int NOT NULL CHECK (number IN (1,2)),
    score         int NOT NULL DEFAULT 0,
    wickets       int NOT NULL DEFAULT 0 CHECK (wickets BETWEEN 0 AND 10),
    legal_balls   int NOT NULL DEFAULT 0,
    started_over  int NOT NULL DEFAULT 0,
    striker       int NOT NULL DEFAULT 0,
    non_striker   int NOT NULL DEFAULT 1,
    next_batter   int NOT NULL DEFAULT 2,
    target        int,
    complete      boolean NOT NULL DEFAULT false,
    summary       varchar(600),
    created_at    timestamptz NOT NULL DEFAULT now(),
    UNIQUE (match_id, game_no, number)
);

CREATE TABLE balls (
    id             bigserial PRIMARY KEY,
    match_id       varchar(40) NOT NULL REFERENCES matches(id),
    innings_id     bigint NOT NULL REFERENCES innings(id),
    seq            bigint NOT NULL,
    over_no        int NOT NULL,
    ball_no        int NOT NULL,
    batter         varchar(60) NOT NULL,
    bowler         varchar(60) NOT NULL,
    runs_bat       int NOT NULL,
    extra_type     varchar(10) NOT NULL,
    extra_runs     int NOT NULL,
    wicket_type    varchar(10),
    dismissed      varchar(60),
    score          int NOT NULL,
    wickets        int NOT NULL,
    legal_balls    int NOT NULL,
    target         int,
    innings_end    boolean NOT NULL,
    open_innings   int NOT NULL,
    open_over      int NOT NULL,
    created_at     timestamptz NOT NULL DEFAULT now(),
    UNIQUE (match_id, seq)
);
CREATE INDEX balls_innings_idx ON balls (innings_id, seq);
CREATE INDEX balls_created_idx ON balls (created_at);

CREATE TABLE ai_commentary (
    ball_id    bigint PRIMARY KEY REFERENCES balls(id) ON DELETE CASCADE,
    text       varchar(300) NOT NULL,
    source     varchar(10)  NOT NULL CHECK (source IN ('AI','TEMPLATE')),
    created_at timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE predictions (
    id         bigserial PRIMARY KEY,
    user_id    uuid   NOT NULL REFERENCES users(id),
    innings_id bigint NOT NULL REFERENCES innings(id),
    over_no    int    NOT NULL CHECK (over_no BETWEEN 1 AND 20),
    bucket     varchar(5) NOT NULL CHECK (bucket IN ('0-5','6-10','11+')),
    status     varchar(8) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','SCORED','VOID')),
    points     int NOT NULL DEFAULT 0,
    over_runs  int,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT predictions_once UNIQUE (user_id, innings_id, over_no)
);
CREATE INDEX predictions_over_idx ON predictions (innings_id, over_no);

CREATE TABLE leaderboard_entries (
    id       bigserial PRIMARY KEY,
    user_id  uuid NOT NULL REFERENCES users(id),
    match_id varchar(40) NOT NULL REFERENCES matches(id),
    points   int NOT NULL DEFAULT 0,
    correct  int NOT NULL DEFAULT 0,
    total    int NOT NULL DEFAULT 0,
    UNIQUE (user_id, match_id)
);
CREATE INDEX leaderboard_rank_idx ON leaderboard_entries (match_id, points DESC);

CREATE TABLE chat_messages (
    id         bigserial PRIMARY KEY,
    match_id   varchar(40) NOT NULL REFERENCES matches(id),
    user_id    uuid NOT NULL REFERENCES users(id),
    user_name  varchar(60) NOT NULL,
    text       varchar(280) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX chat_match_idx ON chat_messages (match_id, id DESC);

CREATE TABLE audit_events (
    id         bigserial PRIMARY KEY,
    type       varchar(30) NOT NULL,
    user_id    uuid,
    created_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO matches (id, team_a, team_b) VALUES ('demo', 'Mumbai Meteors', 'Delhi Dynamos');
INSERT INTO innings (match_id, game_no, number) VALUES ('demo', 1, 1);
