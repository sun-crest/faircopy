create table app_user (
    id uuid primary key,
    email text not null unique,
    password_hash text not null,
    display_name text not null,
    created_at timestamptz not null default now()
);

create table operator_account (
    id uuid primary key,
    email text not null unique,
    password_hash text not null,
    created_at timestamptz not null default now()
);

create table operator_session (
    id uuid primary key,
    operator_id uuid not null references operator_account (id),
    created_at timestamptz not null default now(),
    expires_at timestamptz not null
);

create table organization (
    id uuid primary key,
    name text not null,
    deleted_at timestamptz,
    banned_at timestamptz,
    seat_limit integer,
    project_limit integer,
    attachment_byte_limit bigint,
    created_at timestamptz not null default now()
);

create table session (
    id uuid primary key,
    user_id uuid not null references app_user (id),
    org_id uuid not null references organization (id),
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,
    unique (org_id, id)
);

create index session_user_org_idx on session (org_id, user_id);

create table org_membership (
    org_id uuid not null references organization (id),
    user_id uuid not null references app_user (id),
    role text not null,
    created_at timestamptz not null default now(),
    primary key (org_id, user_id),
    constraint org_membership_role_chk check (role in ('owner', 'org_admin', 'member'))
);

create unique index org_one_owner_idx on org_membership (org_id) where role = 'owner';

create table invitation (
    id uuid primary key,
    org_id uuid not null references organization (id),
    email text not null,
    invited_by_user_id uuid not null references app_user (id),
    existing_user_id uuid references app_user (id),
    consumed_at timestamptz,
    created_at timestamptz not null default now(),
    unique (org_id, id)
);

create table project (
    id uuid primary key,
    org_id uuid not null references organization (id),
    host_label text not null unique,
    nav_policy text not null,
    latest_version_id uuid,
    deleted_at timestamptz,
    host_disabled_at timestamptz,
    created_at timestamptz not null default now(),
    unique (org_id, id),
    constraint project_host_label_chk check (
        host_label ~ '^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$'
    ),
    constraint project_nav_policy_chk check (nav_policy in ('by_tag', 'whole_spec'))
);

create table product_version (
    id uuid primary key,
    org_id uuid not null,
    project_id uuid not null,
    label text not null,
    published_at timestamptz,
    created_at timestamptz not null default now(),
    unique (org_id, id),
    unique (org_id, project_id, id),
    unique (project_id, label),
    constraint product_version_label_chk check (char_length(label) > 0),
    foreign key (org_id, project_id) references project (org_id, id)
);

alter table project
    add constraint project_latest_version_fk
    foreign key (org_id, id, latest_version_id)
    references product_version (org_id, project_id, id);

create table project_membership (
    org_id uuid not null,
    project_id uuid not null,
    user_id uuid not null references app_user (id),
    role text not null,
    created_at timestamptz not null default now(),
    primary key (project_id, user_id),
    constraint project_membership_role_chk check (role in ('project_admin', 'editor')),
    foreign key (org_id, project_id) references project (org_id, id)
);

create index project_membership_org_idx on project_membership (org_id);

create table attachment (
    id uuid primary key,
    org_id uuid not null references organization (id),
    object_key text not null,
    filename text not null,
    content_type text not null,
    byte_size bigint not null,
    created_by uuid not null references app_user (id),
    created_at timestamptz not null default now(),
    unique (org_id, id),
    constraint attachment_object_key_chk check (char_length(object_key) > 0),
    constraint attachment_byte_size_chk check (byte_size >= 0)
);

create table project_portal (
    project_id uuid primary key,
    org_id uuid not null,
    display_name text not null,
    logo_attachment_id uuid,
    primary_color text,
    foreign key (org_id, project_id) references project (org_id, id),
    foreign key (org_id, logo_attachment_id) references attachment (org_id, id)
);

create table spec (
    id uuid primary key,
    org_id uuid not null,
    project_id uuid not null,
    version_id uuid not null,
    label text not null,
    draft_document text not null,
    published_document text,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    unique (org_id, id),
    foreign key (org_id, project_id, version_id) references product_version (org_id, project_id, id)
);

create table node (
    id uuid primary key,
    org_id uuid not null,
    project_id uuid not null,
    version_id uuid not null,
    kind text not null,
    visibility text not null default 'internal',
    spec_id uuid,
    api_tag text,
    created_by uuid not null references app_user (id),
    created_at timestamptz not null default now(),
    unique (org_id, id),
    unique (org_id, project_id, version_id, id),
    constraint node_kind_chk check (kind in ('page', 'api_group')),
    constraint node_visibility_chk check (visibility in ('internal', 'public')),
    foreign key (org_id, project_id, version_id) references product_version (org_id, project_id, id),
    foreign key (org_id, spec_id) references spec (org_id, id)
);

create unique index node_api_tag_idx on node (spec_id, api_tag)
    where kind = 'api_group' and api_tag is not null;

create unique index node_whole_spec_group_idx on node (spec_id)
    where kind = 'api_group' and api_tag is null;

create table node_draft (
    node_id uuid primary key,
    org_id uuid not null,
    project_id uuid not null,
    version_id uuid not null,
    title text not null,
    slug text not null,
    parent_id uuid references node (id),
    sort integer not null,
    body text not null default '',
    plain_text text not null default '',
    search_vector tsvector generated always as (to_tsvector('simple', plain_text)) stored,
    removed_at timestamptz,
    unique (org_id, node_id),
    constraint node_draft_slug_chk check (char_length(slug) > 0),
    foreign key (org_id, project_id, version_id, node_id)
        references node (org_id, project_id, version_id, id)
);

create unique index node_draft_slug_idx on node_draft (version_id, slug) where removed_at is null;

create index node_draft_search_idx on node_draft using gin (search_vector);

create table node_snapshot (
    node_id uuid primary key,
    org_id uuid not null,
    project_id uuid not null,
    version_id uuid not null,
    title text not null,
    slug text not null,
    parent_id uuid references node (id),
    sort integer not null,
    body text not null,
    plain_text text not null,
    search_vector tsvector generated always as (to_tsvector('simple', plain_text)) stored,
    published_at timestamptz not null,
    unique (org_id, node_id),
    unique (version_id, slug),
    constraint node_snapshot_slug_chk check (char_length(slug) > 0),
    foreign key (org_id, project_id, version_id, node_id)
        references node (org_id, project_id, version_id, id)
);

create index node_snapshot_search_idx on node_snapshot using gin (search_vector);

create table operation_draft (
    id uuid primary key,
    org_id uuid not null,
    project_id uuid not null,
    version_id uuid not null,
    spec_id uuid not null,
    node_id uuid not null,
    method text not null,
    path text not null,
    operation_id text,
    summary text,
    description text,
    tags text[] not null default '{}',
    plain_text text not null default '',
    search_vector tsvector generated always as (to_tsvector('simple', plain_text)) stored,
    unique (org_id, id),
    unique (spec_id, method, path),
    foreign key (org_id, spec_id) references spec (org_id, id),
    foreign key (org_id, node_id) references node (org_id, id),
    foreign key (org_id, project_id, version_id) references product_version (org_id, project_id, id)
);

create index operation_draft_search_idx on operation_draft using gin (search_vector);

create table operation_snapshot (
    id uuid primary key,
    org_id uuid not null,
    project_id uuid not null,
    version_id uuid not null,
    spec_id uuid not null,
    node_id uuid not null,
    method text not null,
    path text not null,
    operation_id text,
    summary text,
    description text,
    tags text[] not null default '{}',
    plain_text text not null default '',
    search_vector tsvector generated always as (to_tsvector('simple', plain_text)) stored,
    published_at timestamptz not null,
    unique (org_id, id),
    unique (spec_id, method, path),
    foreign key (org_id, spec_id) references spec (org_id, id),
    foreign key (org_id, node_id) references node (org_id, id),
    foreign key (org_id, project_id, version_id) references product_version (org_id, project_id, id)
);

create index operation_snapshot_search_idx on operation_snapshot using gin (search_vector);

create table audit_event (
    id uuid primary key,
    org_id uuid not null references organization (id),
    actor_user_id uuid not null references app_user (id),
    action text not null,
    object_type text not null,
    object_id uuid not null,
    created_at timestamptz not null default now(),
    unique (org_id, id),
    constraint audit_event_action_chk check (
        action in (
            'member_invited',
            'member_removed',
            'role_changed',
            'version_published',
            'node_unpublished',
            'spec_imported'
        )
    )
);

create index audit_event_org_time_idx on audit_event (org_id, created_at);

create table scheduled_tasks (
    task_name text not null,
    task_instance text not null,
    task_data bytea,
    execution_time timestamptz not null,
    picked boolean not null,
    picked_by text,
    last_success timestamptz,
    last_failure timestamptz,
    consecutive_failures integer,
    last_heartbeat timestamptz,
    version bigint not null,
    priority smallint,
    primary key (task_name, task_instance)
);

create index execution_time_idx on scheduled_tasks (execution_time);
create index last_heartbeat_idx on scheduled_tasks (last_heartbeat);
create index priority_execution_time_idx on scheduled_tasks (priority desc, execution_time asc);
