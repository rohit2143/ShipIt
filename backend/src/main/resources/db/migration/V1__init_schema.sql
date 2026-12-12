CREATE TABLE public.app_routes (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    active boolean NOT NULL,
    active_deployment_id uuid,
    app_identifier character varying(80) NOT NULL,
    container_id character varying(100),
    https_enabled boolean NOT NULL,
    last_synced_at timestamp(6) with time zone,
    nginx_config_path character varying(500),
    subdomain character varying(255) NOT NULL,
    target_port integer,
    project_id uuid NOT NULL
);
CREATE TABLE public.deployment_jobs (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    claimed_at timestamp(6) with time zone,
    claimed_by character varying(255),
    error_message character varying(2000),
    finished_at timestamp(6) with time zone,
    heartbeat_at timestamp(6) with time zone,
    max_retries integer NOT NULL,
    priority integer NOT NULL,
    queued_at timestamp(6) with time zone NOT NULL,
    retry_count integer NOT NULL,
    status character varying(30) NOT NULL,
    type character varying(30) NOT NULL,
    deployment_id uuid NOT NULL,
    CONSTRAINT deployment_jobs_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'RUNNING'::character varying, 'COMPLETED'::character varying, 'FAILED'::character varying, 'CANCELLED'::character varying])::text[]))),
    CONSTRAINT deployment_jobs_type_check CHECK (((type)::text = ANY ((ARRAY['DEPLOYMENT'::character varying, 'ROLLBACK'::character varying])::text[])))
);
CREATE TABLE public.deployment_logs (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    message text NOT NULL,
    sequence_number bigint NOT NULL,
    source character varying(20) NOT NULL,
    stage character varying(30) NOT NULL,
    "timestamp" timestamp(6) with time zone NOT NULL,
    deployment_id uuid NOT NULL,
    CONSTRAINT deployment_logs_source_check CHECK (((source)::text = ANY ((ARRAY['STDOUT'::character varying, 'STDERR'::character varying, 'SYSTEM'::character varying])::text[]))),
    CONSTRAINT deployment_logs_stage_check CHECK (((stage)::text = ANY ((ARRAY['CLONING'::character varying, 'DETECTING'::character varying, 'BUILDING'::character varying, 'STARTING'::character varying, 'HEALTH_CHECKING'::character varying, 'CONTAINER'::character varying, 'SYSTEM'::character varying])::text[])))
);
CREATE TABLE public.deployments (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    commit_author character varying(100),
    commit_branch character varying(100) NOT NULL,
    commit_message character varying(1000),
    commit_sha character varying(40),
    container_id character varying(100),
    container_port integer,
    docker_image_tag character varying(255),
    error_message character varying(1000),
    finished_at timestamp(6) with time zone,
    queued_at timestamp(6) with time zone NOT NULL,
    started_at timestamp(6) with time zone,
    status character varying(30) NOT NULL,
    trigger_type character varying(30) NOT NULL,
    project_id uuid NOT NULL,
    rollback_from_deployment_id uuid,
    CONSTRAINT deployments_status_check CHECK (((status)::text = ANY ((ARRAY['QUEUED'::character varying, 'CLONING'::character varying, 'DETECTING'::character varying, 'BUILDING'::character varying, 'STARTING'::character varying, 'HEALTH_CHECKING'::character varying, 'SUCCESS'::character varying, 'FAILED'::character varying, 'CANCELLED'::character varying])::text[]))),
    CONSTRAINT deployments_trigger_type_check CHECK (((trigger_type)::text = ANY ((ARRAY['MANUAL'::character varying, 'WEBHOOK'::character varying, 'RETRY'::character varying, 'ROLLBACK'::character varying])::text[])))
);
CREATE TABLE public.github_connections (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    account_avatar_url character varying(512),
    account_id bigint,
    account_login character varying(100),
    account_type character varying(20),
    connected_at timestamp(6) with time zone,
    installation_id bigint NOT NULL,
    permissions text,
    repository_selection character varying(20),
    status character varying(30) NOT NULL,
    user_id uuid NOT NULL,
    CONSTRAINT github_connections_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING_VERIFICATION'::character varying, 'CONNECTED'::character varying, 'DISCONNECTED'::character varying, 'SUSPENDED'::character varying, 'UNINSTALLED'::character varying])::text[])))
);
CREATE TABLE public.github_installation_states (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    state_hash character varying(64) NOT NULL,
    used boolean NOT NULL,
    user_id uuid NOT NULL
);
CREATE TABLE public.github_repositories (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    clone_url character varying(512) NOT NULL,
    default_branch character varying(100) NOT NULL,
    full_name character varying(200) NOT NULL,
    github_repo_id bigint NOT NULL,
    html_url character varying(512) NOT NULL,
    is_private boolean NOT NULL,
    name character varying(100) NOT NULL,
    owner_avatar_url character varying(512),
    owner_login character varying(100) NOT NULL,
    webhook_id bigint,
    connection_id uuid NOT NULL,
    user_id uuid NOT NULL
);
CREATE TABLE public.github_webhook_deliveries (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    delivery_id character varying(64) NOT NULL,
    error_message text,
    event_type character varying(64) NOT NULL,
    payload_hash character varying(64) NOT NULL,
    processed_at timestamp(6) with time zone,
    status character varying(32) NOT NULL,
    CONSTRAINT github_webhook_deliveries_status_check CHECK (((status)::text = ANY ((ARRAY['RECEIVED'::character varying, 'PROCESSED'::character varying, 'IGNORED'::character varying, 'FAILED'::character varying])::text[])))
);
CREATE TABLE public.project_environment_variables (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    is_secret boolean NOT NULL,
    key character varying(255) NOT NULL,
    value text NOT NULL,
    project_id uuid NOT NULL
);
CREATE TABLE public.projects (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    auto_deploy boolean NOT NULL,
    build_command character varying(500),
    deployment_branch character varying(100) NOT NULL,
    description character varying(500),
    name character varying(100) NOT NULL,
    normalized_name character varying(100) NOT NULL,
    port integer NOT NULL,
    root_directory character varying(255) NOT NULL,
    start_command character varying(500),
    status character varying(32) NOT NULL,
    repository_id uuid NOT NULL,
    user_id uuid NOT NULL,
    CONSTRAINT chk_projects_port_range CHECK (((port >= 1) AND (port <= 65535))),
    CONSTRAINT projects_port_check CHECK (((port <= 65535) AND (port >= 1))),
    CONSTRAINT projects_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'ARCHIVED'::character varying, 'SUSPENDED'::character varying])::text[])))
);
CREATE TABLE public.refresh_tokens (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    family_id uuid NOT NULL,
    ip_address character varying(45),
    revoked_at timestamp(6) with time zone,
    token_hash character varying(64) NOT NULL,
    user_agent character varying(512),
    user_id uuid NOT NULL
);
CREATE TABLE public.rollback_history (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    completed_at timestamp(6) with time zone,
    docker_image_tag character varying(255) NOT NULL,
    error_message character varying(1000),
    previous_deployment_id uuid,
    reason character varying(500),
    status character varying(30) NOT NULL,
    project_id uuid NOT NULL,
    rollback_deployment_id uuid NOT NULL,
    target_deployment_id uuid NOT NULL,
    triggered_by_user_id uuid,
    CONSTRAINT rollback_history_status_check CHECK (((status)::text = ANY ((ARRAY['IN_PROGRESS'::character varying, 'SUCCEEDED'::character varying, 'FAILED'::character varying])::text[])))
);
CREATE TABLE public.security_tokens (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    token_hash character varying(64) NOT NULL,
    token_type character varying(30) NOT NULL,
    used_at timestamp(6) with time zone,
    user_id uuid NOT NULL,
    CONSTRAINT security_tokens_token_type_check CHECK (((token_type)::text = ANY ((ARRAY['EMAIL_VERIFICATION'::character varying, 'PASSWORD_RESET'::character varying])::text[])))
);
CREATE TABLE public.user_auth_identities (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    password_hash character varying(255),
    provider character varying(20) NOT NULL,
    provider_user_id character varying(255) NOT NULL,
    user_id uuid NOT NULL,
    CONSTRAINT user_auth_identities_provider_check CHECK (((provider)::text = ANY ((ARRAY['LOCAL'::character varying, 'GITHUB'::character varying, 'GOOGLE'::character varying])::text[])))
);
CREATE TABLE public.users (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    email character varying(255) NOT NULL,
    email_verified boolean NOT NULL,
    name character varying(100) NOT NULL,
    role character varying(20) NOT NULL,
    status character varying(20) NOT NULL,
    CONSTRAINT users_role_check CHECK (((role)::text = ANY ((ARRAY['ROLE_USER'::character varying, 'ROLE_ADMIN'::character varying])::text[]))),
    CONSTRAINT users_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'PENDING_VERIFICATION'::character varying, 'SUSPENDED'::character varying])::text[])))
);
ALTER TABLE ONLY public.app_routes
    ADD CONSTRAINT app_routes_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.deployment_jobs
    ADD CONSTRAINT deployment_jobs_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.deployment_logs
    ADD CONSTRAINT deployment_logs_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.deployments
    ADD CONSTRAINT deployments_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.github_connections
    ADD CONSTRAINT github_connections_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.github_installation_states
    ADD CONSTRAINT github_installation_states_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.github_repositories
    ADD CONSTRAINT github_repositories_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.github_webhook_deliveries
    ADD CONSTRAINT github_webhook_deliveries_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT idx_refresh_tokens_hash UNIQUE (token_hash);
ALTER TABLE ONLY public.security_tokens
    ADD CONSTRAINT idx_security_tokens_hash UNIQUE (token_hash);
ALTER TABLE ONLY public.users
    ADD CONSTRAINT idx_users_email UNIQUE (email);
ALTER TABLE ONLY public.github_webhook_deliveries
    ADD CONSTRAINT idx_webhook_delivery_id UNIQUE (delivery_id);
ALTER TABLE ONLY public.project_environment_variables
    ADD CONSTRAINT project_environment_variables_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.projects
    ADD CONSTRAINT projects_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT refresh_tokens_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.rollback_history
    ADD CONSTRAINT rollback_history_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.security_tokens
    ADD CONSTRAINT security_tokens_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.app_routes
    ADD CONSTRAINT uk_app_routes_app_identifier UNIQUE (app_identifier);
ALTER TABLE ONLY public.app_routes
    ADD CONSTRAINT uk_app_routes_project_id UNIQUE (project_id);
ALTER TABLE ONLY public.app_routes
    ADD CONSTRAINT uk_app_routes_subdomain UNIQUE (subdomain);
ALTER TABLE ONLY public.github_connections
    ADD CONSTRAINT uk_github_connections_installation_id UNIQUE (installation_id);
ALTER TABLE ONLY public.github_installation_states
    ADD CONSTRAINT uk_github_installation_states_hash UNIQUE (state_hash);
ALTER TABLE ONLY public.github_repositories
    ADD CONSTRAINT uk_github_repositories_repo_id UNIQUE (github_repo_id);
ALTER TABLE ONLY public.user_auth_identities
    ADD CONSTRAINT uk_identity_provider_user_id UNIQUE (provider, provider_user_id);
ALTER TABLE ONLY public.user_auth_identities
    ADD CONSTRAINT uk_identity_user_provider UNIQUE (user_id, provider);
ALTER TABLE ONLY public.project_environment_variables
    ADD CONSTRAINT uk_project_env_vars_project_key UNIQUE (project_id, key);
ALTER TABLE ONLY public.projects
    ADD CONSTRAINT uk_projects_user_normalized_name UNIQUE (user_id, normalized_name);
ALTER TABLE ONLY public.user_auth_identities
    ADD CONSTRAINT user_auth_identities_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);
CREATE INDEX idx_app_routes_active ON public.app_routes USING btree (active);
CREATE INDEX idx_deployment_logs_dep_seq ON public.deployment_logs USING btree (deployment_id, sequence_number);
CREATE INDEX idx_deployment_logs_dep_stage ON public.deployment_logs USING btree (deployment_id, stage);
CREATE INDEX idx_deployment_logs_timestamp ON public.deployment_logs USING btree ("timestamp");
CREATE INDEX idx_deployments_project_created_at ON public.deployments USING btree (project_id, created_at);
CREATE INDEX idx_deployments_project_id ON public.deployments USING btree (project_id);
CREATE INDEX idx_deployments_status ON public.deployments USING btree (status);
CREATE INDEX idx_github_connections_status ON public.github_connections USING btree (status);
CREATE INDEX idx_github_connections_user_id ON public.github_connections USING btree (user_id);
CREATE INDEX idx_github_installation_states_user ON public.github_installation_states USING btree (user_id);
CREATE INDEX idx_github_repositories_connection_id ON public.github_repositories USING btree (connection_id);
CREATE INDEX idx_github_repositories_full_name ON public.github_repositories USING btree (full_name);
CREATE INDEX idx_github_repositories_user_id ON public.github_repositories USING btree (user_id);
CREATE INDEX idx_identities_provider_lookup ON public.user_auth_identities USING btree (provider, provider_user_id);
CREATE INDEX idx_identities_user_id ON public.user_auth_identities USING btree (user_id);
CREATE INDEX idx_jobs_claimed_by_status ON public.deployment_jobs USING btree (claimed_by, status);
CREATE INDEX idx_jobs_deployment_id ON public.deployment_jobs USING btree (deployment_id);
CREATE INDEX idx_jobs_status_heartbeat ON public.deployment_jobs USING btree (status, heartbeat_at);
CREATE INDEX idx_jobs_status_priority_queued ON public.deployment_jobs USING btree (status, priority, queued_at);
CREATE INDEX idx_project_env_vars_project_id ON public.project_environment_variables USING btree (project_id);
CREATE INDEX idx_projects_repository_id ON public.projects USING btree (repository_id);
CREATE INDEX idx_projects_user_id ON public.projects USING btree (user_id);
CREATE INDEX idx_projects_webhook_lookup ON public.projects USING btree (repository_id, deployment_branch, auto_deploy, status);
CREATE INDEX idx_refresh_tokens_family ON public.refresh_tokens USING btree (family_id);
CREATE INDEX idx_refresh_tokens_user ON public.refresh_tokens USING btree (user_id);
CREATE INDEX idx_rollback_history_project_created ON public.rollback_history USING btree (project_id, created_at);
CREATE INDEX idx_rollback_history_rollback_dep ON public.rollback_history USING btree (rollback_deployment_id);
CREATE INDEX idx_security_tokens_user_type ON public.security_tokens USING btree (user_id, token_type);
CREATE INDEX idx_webhook_created_at ON public.github_webhook_deliveries USING btree (created_at);
ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT fk1lih5y2npsf8u5o3vhdb9y0os FOREIGN KEY (user_id) REFERENCES public.users(id);
ALTER TABLE ONLY public.github_installation_states
    ADD CONSTRAINT fk37q1t0vnbv107w8049k73laej FOREIGN KEY (user_id) REFERENCES public.users(id);
ALTER TABLE ONLY public.security_tokens
    ADD CONSTRAINT fk46s4o9lvmc126eunrti8fr76h FOREIGN KEY (user_id) REFERENCES public.users(id);
ALTER TABLE ONLY public.deployment_logs
    ADD CONSTRAINT fk764tb0nqbrsgbhqp1kmvb1bpd FOREIGN KEY (deployment_id) REFERENCES public.deployments(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.rollback_history
    ADD CONSTRAINT fk7h1n7cqqjn8tyth689nt0ao9j FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.rollback_history
    ADD CONSTRAINT fk7ilcscn8l4msfl4dr4assxteo FOREIGN KEY (target_deployment_id) REFERENCES public.deployments(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.rollback_history
    ADD CONSTRAINT fk8p6ex2u7tvmpbn6o55hb3gp2h FOREIGN KEY (triggered_by_user_id) REFERENCES public.users(id) ON DELETE SET NULL;
ALTER TABLE ONLY public.project_environment_variables
    ADD CONSTRAINT fk_project_env_vars_project_id FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.user_auth_identities
    ADD CONSTRAINT fkb842ijimhojgn7bvqalxekuu3 FOREIGN KEY (user_id) REFERENCES public.users(id);
ALTER TABLE ONLY public.github_repositories
    ADD CONSTRAINT fkc7707lu3ymje1v3i0u8yik8qb FOREIGN KEY (user_id) REFERENCES public.users(id);
ALTER TABLE ONLY public.projects
    ADD CONSTRAINT fkhswfwa3ga88vxv1pmboss6jhm FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.deployment_jobs
    ADD CONSTRAINT fkkhi3htfvtj5fl8u9add08bpfa FOREIGN KEY (deployment_id) REFERENCES public.deployments(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.rollback_history
    ADD CONSTRAINT fkm48f155aiktmy3mjs1tl21alo FOREIGN KEY (rollback_deployment_id) REFERENCES public.deployments(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.deployments
    ADD CONSTRAINT fko0oavubuau58vb0njxxaqdxxt FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.projects
    ADD CONSTRAINT fkppd89ccf60bsqndbr01vn5hon FOREIGN KEY (repository_id) REFERENCES public.github_repositories(id) ON DELETE RESTRICT;
ALTER TABLE ONLY public.app_routes
    ADD CONSTRAINT fkqrfru2tivt28s6ruawtobfacg FOREIGN KEY (project_id) REFERENCES public.projects(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.github_connections
    ADD CONSTRAINT fkt86cuv7eu5e08k3c22hikvbn3 FOREIGN KEY (user_id) REFERENCES public.users(id);
ALTER TABLE ONLY public.github_repositories
    ADD CONSTRAINT fktjrsp91tlg2emf6yjwgvpof24 FOREIGN KEY (connection_id) REFERENCES public.github_connections(id);
