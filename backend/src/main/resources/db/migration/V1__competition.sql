-- 知华科技 · MatchDesk
CREATE TABLE contest(
 id int primary key auto_increment,title varchar(80) not null,venue varchar(80) not null,
 starts varchar(16) not null,ends varchar(16) not null,opens varchar(16) not null,closes varchar(16) not null,
 cap int not null,perorder int not null,fields varchar(512) not null,guide varchar(800) not null,
 refunds varchar(8) not null,standby int not null,cover varchar(16) not null,state varchar(16) not null,rev int default 1 not null
);
CREATE TABLE account(
 id int primary key auto_increment,login varchar(32) unique not null,label varchar(40) not null,passhash varchar(100) not null,
 kind varchar(16) not null,scope int references contest(id),enabled boolean default true,revision int default 1,created datetime not null
);
CREATE TABLE audit(
 id bigint primary key auto_increment,actor varchar(32),event varchar(32),target varchar(300),result varchar(10),created datetime
);
CREATE TABLE ticket(
 id int primary key auto_increment,cid int not null,title varchar(48) not null,fee int not null,cap int not null,state varchar(12) not null,rev int default 1,
 unique(cid,title),foreign key(cid) references contest(id)
);
CREATE TABLE channel(
 id int primary key auto_increment,cid int not null,title varchar(48),code char(36) unique,state varchar(12),unique(cid,title),foreign key(cid) references contest(id)
);
CREATE TABLE notice(
 id int primary key auto_increment,cid int not null,title varchar(60),body varchar(800),state varchar(12),created datetime,foreign key(cid) references contest(id)
);
CREATE TABLE entrant(
 id int primary key auto_increment,cid int not null,tid int not null,sourceid int,
 batch char(36) not null,passcode char(36) unique not null,scan char(36) unique not null,
 title varchar(40) not null,phone varchar(11) not null,answers varchar(1000) not null,fee int not null,
 state varchar(12) not null,pool varchar(20) default '',score varchar(60) default '',rev int default 1,
 created datetime not null,checked datetime,
 livephone varchar(11) generated always as (if(state in ('已取消','已退款'),null,phone)) stored,
 unique(cid,livephone),index(cid,state,tid),index(batch),
 foreign key(cid) references contest(id),foreign key(tid) references ticket(id),foreign key(sourceid) references channel(id)
);
CREATE TABLE ledger(
 id bigint primary key auto_increment,cid int not null,eid int not null,actor varchar(32),title varchar(20),amount int,memo varchar(100),created datetime,
 foreign key(eid) references entrant(id),index(cid,created)
);
CREATE TABLE fixture(
 id int primary key auto_increment,cid int not null,mode varchar(12) not null,pool varchar(20),stage int,slot int,
 home int,away int,hs int,vs int,winner int,state varchar(16),unique(cid,pool,stage,slot),
 foreign key(cid) references contest(id),foreign key(home) references entrant(id), foreign key(away) references entrant(id)
);
CREATE TABLE change_log(
 id int primary key auto_increment,cid int,eid int,actor varchar(32),prior varchar(60),score varchar(60),memo varchar(100),created datetime,foreign key(eid) references entrant(id)
);
