package com.sca.rainalert;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Background job that JobScheduler runs every ~15 minutes. */
public class RainCheckJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(() -> {
            RainChecker.runCheck(getApplicationContext(), false);
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
