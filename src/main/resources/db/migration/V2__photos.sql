create table photos (
    id bigint auto_increment primary key,
    content mediumblob not null
);
alter table accounts add column avatar bigint;
alter table posts add column photo bigint;
alter table accounts add foreign key (avatar) references photos(id);
alter table posts add foreign key (photo) references photos(id);
