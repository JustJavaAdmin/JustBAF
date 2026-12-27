-- psql-only, trusted deployment DBA, after V9 and control-plane role setup.
-- Required -v parameters: bootstrap_issuer, bootstrap_subject, bootstrap_approval.
-- Approval is an audited change/ticket reference, never a password or bearer token.
\set ON_ERROR_STOP on
\if :{?bootstrap_issuer}
\else
\echo 'Missing bootstrap_issuer'
\quit 1
\endif
\if :{?bootstrap_subject}
\else
\echo 'Missing bootstrap_subject'
\quit 1
\endif
\if :{?bootstrap_approval}
\else
\echo 'Missing bootstrap_approval'
\quit 1
\endif
BEGIN;
SELECT (state='CONSUMED') AS already_consumed FROM public.baf_bootstrap_control WHERE singleton FOR UPDATE \gset
\if :already_consumed
ROLLBACK;
\echo 'Bootstrap has been consumed. It cannot be reopened.'
\quit 1
\endif
SELECT EXISTS(SELECT 1 FROM public.baf_platform_entitlement) AS existing_platform \gset
\if :existing_platform
ROLLBACK;
\echo 'An existing platform entitlement requires controlled recovery, not initial bootstrap.'
\quit 1
\endif
UPDATE public.baf_bootstrap_control SET state='READY',approved_issuer=:'bootstrap_issuer',
 approved_subject=:'bootstrap_subject',approved_by=:'bootstrap_approval',
 expires_at=clock_timestamp()+interval '15 minutes' WHERE singleton;
COMMIT;
