-- Ensure existing databases created before Module 10 accept ROLLBACK trigger/job enum values
ALTER TABLE public.deployment_jobs DROP CONSTRAINT IF EXISTS deployment_jobs_type_check;
ALTER TABLE public.deployment_jobs
    ADD CONSTRAINT deployment_jobs_type_check
    CHECK (((type)::text = ANY ((ARRAY['DEPLOYMENT'::character varying, 'ROLLBACK'::character varying])::text[])));

ALTER TABLE public.deployments DROP CONSTRAINT IF EXISTS deployments_trigger_type_check;
ALTER TABLE public.deployments
    ADD CONSTRAINT deployments_trigger_type_check
    CHECK (((trigger_type)::text = ANY ((ARRAY['MANUAL'::character varying, 'WEBHOOK'::character varying, 'RETRY'::character varying, 'ROLLBACK'::character varying])::text[])));
