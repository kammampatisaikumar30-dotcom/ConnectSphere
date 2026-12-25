create table accounts (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    handle varchar(32) not null unique,
    email varchar(254) not null unique,
    password_hash varchar(100) not null,
    display_name varchar(60) not null,
    bio varchar(500) not null,
    dark boolean not null,
    hide_status boolean not null,
    followers_only boolean not null,
    admin boolean not null
);

create table circles (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    name varchar(80) not null unique,
    description varchar(500) not null,
    owner_id bigint not null,
    foreign key (owner_id) references accounts(id)
);

create table memberships (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    member_id bigint not null,
    circle_id bigint not null,
    foreign key (member_id) references accounts(id),
    foreign key (circle_id) references circles(id),
    unique (member_id,circle_id)
);

create table follows (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    member_id bigint not null,
    target_id bigint not null,
    foreign key (member_id) references accounts(id),
    foreign key (target_id) references accounts(id),
    unique (member_id,target_id)
);

create table posts (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    author_id bigint not null,
    body varchar(3000) not null,
    circle_id bigint,
    original_id bigint,
    hidden boolean not null,
    foreign key (author_id) references accounts(id),
    foreign key (circle_id) references circles(id),
    foreign key (original_id) references posts(id)
);

create table remarks (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    author_id bigint not null,
    post_id bigint not null,
    parent_id bigint,
    body varchar(1000) not null,
    foreign key (author_id) references accounts(id),
    foreign key (post_id) references posts(id),
    foreign key (parent_id) references remarks(id)
);

create table reactions (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    member_id bigint not null,
    post_id bigint not null,
    foreign key (member_id) references accounts(id),
    foreign key (post_id) references posts(id),
    unique (member_id,post_id)
);

create table bookmarks (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    member_id bigint not null,
    post_id bigint not null,
    foreign key (member_id) references accounts(id),
    foreign key (post_id) references posts(id),
    unique (member_id,post_id)
);

create table chats (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    sender_id bigint not null,
    recipient_id bigint not null,
    body varchar(2000) not null,
    foreign key (sender_id) references accounts(id),
    foreign key (recipient_id) references accounts(id)
);

create table notices (
    id bigint auto_increment primary key,
    created_at timestamp(6) not null,
    actor_id bigint not null,
    recipient_id bigint not null,
    kind varchar(24) not null,
    post_id bigint,
    seen boolean not null,
    foreign key (actor_id) references accounts(id),
    foreign key (recipient_id) references accounts(id),
    foreign key (post_id) references posts(id)
);

create index conversation on chats(sender_id,recipient_id,id);
create index inbox on notices(recipient_id,id);
create index timeline on posts(author_id,id);
create index threads on remarks(post_id,id);
