// The guest's refund if they cancel, by date. Mirrors backend pricing/CancellationRefundPolicy:
// FLEXIBLE (and hotel rooms): 100% until the day before check-in; MODERATE: 100% from 5 days before, then 50%;
// STRICT: 100% from 14 days before, 50% from 7, nothing later. "lastDay" is the last day that still gets it.

const STEPS = {
    FLEXIBLE: [{ percent: 100, daysBefore: 1 }],
    MODERATE: [{ percent: 100, daysBefore: 5 }, { percent: 50, daysBefore: 1 }],
    STRICT: [{ percent: 100, daysBefore: 14 }, { percent: 50, daysBefore: 7 }]
};

function dayOnly(value) {
    const date = value instanceof Date ? value : new Date(value);
    return new Date(date.getFullYear(), date.getMonth(), date.getDate());
}

/** Steps still ahead of `today`, earliest first; an empty list means a cancellation now refunds nothing. */
export function refundSchedule(policy, checkIn, today = new Date()) {
    if (!checkIn) return [];
    const start = dayOnly(checkIn);
    const now = dayOnly(today);
    return (STEPS[policy] || STEPS.FLEXIBLE)
        .map((step) => {
            const lastDay = new Date(start);
            lastDay.setDate(start.getDate() - step.daysBefore);
            return { percent: step.percent, lastDay };
        })
        .filter((step) => step.lastDay.getTime() >= now.getTime());
}
