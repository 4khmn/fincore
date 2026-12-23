--liquibase formatted sql

--changeset scheduler:005-fix-quartz-job-class-name

UPDATE qrtz_job_details
SET job_class_name = 'com.fincore.schedulerservice.scheduler.ScheduledTransferJob'
WHERE job_class_name = 'com.fincore.schedulerservice.quartz.ScheduledTransferJob';
