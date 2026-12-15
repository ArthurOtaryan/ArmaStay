/** "Why ArmaStay" (PRD-2). Every link works on any catalog; none depends on a demo listing. */
const isoDay = (daysAhead, now) => {
    const day = new Date(now.getFullYear(), now.getMonth(), now.getDate() + daysAhead);
    return [day.getFullYear(), String(day.getMonth() + 1).padStart(2, '0'), String(day.getDate()).padStart(2, '0')].join('-');
};

export const HOME_REASONS = [
    {
        id: 'honesty',
        icon: 'fa-circle-check',
        title: { en: 'Honest listings', ru: 'Честность объявлений', hy: 'Ազնիվ հայտարարություններ' },
        text: {
            en: 'We compare the host’s promises with guest reviews and show where they disagree.',
            ru: 'Сверяем обещания хозяина с отзывами гостей и показываем, где они расходятся.',
            hy: 'Տանտիրոջ խոստումները համեմատում ենք հյուրերի կարծիքների հետ և ցույց տալիս տարբերությունները։'
        },
        to: () => '/rooms?sort=checked'
    },
    {
        id: 'price',
        icon: 'fa-scale-balanced',
        title: { en: 'Fair price', ru: 'Честная цена', hy: 'Արդար գին' },
        text: {
            en: 'For your dates you see whether the price is usual, and why it is higher.',
            ru: 'На ваши даты видно, обычная ли цена и почему она выше.',
            hy: 'Ձեր ամսաթվերի համար երևում է՝ գինը սովորակա՞ն է, և ինչու է այն բարձր։'
        },
        // The traffic light needs dates.
        to: (now = new Date()) => `/rooms?checkIn=${isoDay(14, now)}&checkOut=${isoDay(16, now)}`
    },
    {
        id: 'protection',
        icon: 'fa-shield-alt',
        title: { en: 'Event protection', ru: 'Защита событием', hy: 'Միջոցառման պաշտպանություն' },
        text: {
            en: 'Choose a stay whose host agreed to special rules in case your event is cancelled.',
            ru: 'Выберите жильё, где хозяин согласился на особые правила, если событие отменят.',
            hy: 'Ընտրեք կացարան, որի տանտերը համաձայնել է հատուկ կանոնների, եթե միջոցառումը չեղարկվի։'
        },
        to: () => '/rooms?eventProtection=true'
    },
    {
        id: 'route',
        icon: 'fa-route',
        title: { en: 'A route in one booking', ru: 'Маршрут одной бронью', hy: 'Երթուղի մեկ ամրագրմամբ' },
        text: {
            en: 'Several towns, one payment. Either every stay is booked or none is.',
            ru: 'Несколько городов, одна оплата. Бронируется всё жильё или ничего.',
            hy: 'Մի քանի քաղաք, մեկ վճարում։ Ամրագրվում է կա՛մ ամբողջը, կա՛մ ոչինչ։'
        },
        to: () => '/route'
    }
];
