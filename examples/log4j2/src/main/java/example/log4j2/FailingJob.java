package example.log4j2;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.ThreadContext;

public final class FailingJob {

    private static final Logger log = LogManager.getLogger(FailingJob.class);

    public static void main(String[] args) {
        ThreadContext.put("run", "2026-11-21");
        log.info("Job started");
        for (int order = 41; order <= 43; order++) {
            try {
                charge(order);
            } catch (IllegalStateException e) {
                log.error("Order {} failed", order, e);
            }
        }
        log.info("Job finished");
    }

    private static void charge(int order) {
        throw new IllegalStateException("payment gateway timed out for order " + order);
    }
}
