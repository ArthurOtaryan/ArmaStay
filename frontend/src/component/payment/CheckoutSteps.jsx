import React from 'react';
import { CHECKOUT_COPY } from '../../constants/checkoutCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

const STEPS = [CHECKOUT_COPY.stepDetails, CHECKOUT_COPY.stepPay, CHECKOUT_COPY.stepDone];

/** Details → Payment → Done; `current` is the index of the step on screen (2 also marks the last one done). */
const CheckoutSteps = ({ current }) => {
    const { t } = useUiLocale();
    return (
        <ol className="checkout-steps">
            {STEPS.map((step, index) => {
                const done = index < current || (current === STEPS.length - 1 && index === current);
                const state = done ? 'is-done' : index === current ? 'is-current' : '';
                return (
                    <li key={step.en} className={`checkout-step ${state}`} aria-current={index === current ? 'step' : undefined}>
                        <span className="checkout-step-dot" aria-hidden="true">
                            {done ? <i className="fas fa-check"></i> : index + 1}
                        </span>
                        <span className="checkout-step-label">{t(step)}</span>
                    </li>
                );
            })}
        </ol>
    );
};

export default CheckoutSteps;
