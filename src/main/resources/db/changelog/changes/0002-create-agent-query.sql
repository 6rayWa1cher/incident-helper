--liquibase formatted sql

--changeset incident-helper:0002-create-agent-query
create sequence if not exists agent_query_seq increment by 50;

create table if not exists agent_query (
    id             bigint      not null,
    user_prompt    text        not null,
    agent_response jsonb,
    status         varchar(32) not null,
    created_at     timestamptz not null,
    updated_at     timestamptz not null,
    constraint pk_agent_query primary key (id)
);
