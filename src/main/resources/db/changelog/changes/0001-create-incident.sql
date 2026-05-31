--liquibase formatted sql

--changeset incident-helper:0001-create-incident
create table if not exists incident (
    id          uuid        not null,
    ticket      text,
    summary     text        not null,
    description text        not null,
    embedded_at timestamptz,
    created_at  timestamptz not null,
    updated_at  timestamptz not null,
    constraint pk_incident primary key (id)
);
