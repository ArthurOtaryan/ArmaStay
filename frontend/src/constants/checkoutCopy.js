/** Texts of the redesigned checkout: steps, order card, trust notes, confirmation actions. */
export const CHECKOUT_COPY = {
    stepDetails: { en: 'Details', ru: 'Детали', hy: 'Մանրամասներ' },
    stepPay: { en: 'Payment', ru: 'Оплата', hy: 'Վճարում' },
    stepDone: { en: 'Done', ru: 'Готово', hy: 'Պատրաստ է' },
    yourStay: { en: 'Your stay', ru: 'Ваша поездка', hy: 'Ձեր կեցությունը' },
    nights: {
        en: (n) => `${n} ${n === 1 ? 'night' : 'nights'}`,
        ru: (n) => `${n} ${n % 10 === 1 && n % 100 !== 11 ? 'ночь' : (n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14) ? 'ночи' : 'ночей')}`,
        hy: (n) => `${n} գիշեր`
    },
    cardSafe: {
        en: 'Card details go straight to Stripe and never reach ArmaStay servers.',
        ru: 'Данные карты уходят прямо в Stripe и не попадают на серверы ArmaStay.',
        hy: 'Քարտի տվյալներն ուղղակի գնում են Stripe և չեն հասնում ArmaStay-ի սերվերներին։'
    },
    noHiddenFees: { en: 'No hidden fees: the total is final.', ru: 'Без скрытых сборов: итог окончательный.', hy: 'Առանց թաքնված վճարների՝ գումարը վերջնական է։' },
    testMode: {
        en: 'Test mode: card 4242 4242 4242 4242, any future date and any CVC.',
        ru: 'Тестовый режим: карта 4242 4242 4242 4242, любая будущая дата и любой CVC.',
        hy: 'Թեստային ռեժիմ՝ քարտ 4242 4242 4242 4242, ցանկացած ապագա ամսաթիվ և CVC։'
    },
    copy: { en: 'Copy', ru: 'Копировать', hy: 'Պատճենել' },
    copied: { en: 'Copied', ru: 'Скопировано', hy: 'Պատճենված է' },
    addCalendar: { en: 'Add to calendar', ru: 'Добавить в календарь', hy: 'Ավելացնել օրացույցում' },
    myTrips: { en: 'My trips', ru: 'Мои поездки', hy: 'Իմ ուղևորությունները' },
    home: { en: 'Home page', ru: 'На главную', hy: 'Գլխավոր էջ' },
    keepCode: {
        en: 'Keep this number: it finds the booking on the "Find booking" page.',
        ru: 'Сохраните номер: по нему бронь находится на странице «Найти бронь».',
        hy: 'Պահեք համարը՝ դրանով ամրագրումը գտնվում է «Գտնել ամրագրումը» էջում։'
    }
};
