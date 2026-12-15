/** Texts of the redesigned home page: hero, catalog numbers, destinations, assistant card. */
export const HOME_COPY = {
    eyebrow: { en: 'Hotels and homes across Armenia', ru: 'Отели и дома по всей Армении', hy: 'Հյուրանոցներ և տներ ողջ Հայաստանում' },
    trust: [
        { en: 'No hidden fees', ru: 'Без скрытых сборов', hy: 'Առանց թաքնված վճարների' },
        { en: 'Reviews from real stays', ru: 'Отзывы только после проживания', hy: 'Կարծիքներ միայն կեցությունից հետո' },
        { en: 'Event protection', ru: 'Защита события', hy: 'Միջոցառման պաշտպանություն' }
    ],
    statStays: { en: 'stays in the catalog', ru: 'вариантов в каталоге', hy: 'կացարան կատալոգում' },
    statTowns: { en: 'towns of Armenia', ru: 'городов Армении', hy: 'Հայաստանի քաղաք' },
    statReviews: { en: 'guest reviews', ru: 'отзывов гостей', hy: 'հյուրերի կարծիք' },
    destTitle: { en: 'Popular destinations', ru: 'Популярные направления', hy: 'Հայտնի ուղղություններ' },
    destLead: {
        en: 'Where guests stay most often, from the live catalog.',
        ru: 'Где гости останавливаются чаще всего — по живому каталогу.',
        hy: 'Որտեղ են հյուրերն ամենից հաճախ մնում՝ ըստ գործող կատալոգի։'
    },
    destCount: {
        en: (n) => `${n} ${n === 1 ? 'stay' : 'stays'}`,
        ru: (n) => `${n} ${n % 10 === 1 && n % 100 !== 11 ? 'вариант' : (n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14) ? 'варианта' : 'вариантов')}`,
        hy: (n) => `${n} կացարան`
    },
    seeAll: { en: 'See all', ru: 'Смотреть все', hy: 'Տեսնել բոլորը' },
    topLead: {
        en: 'Highest rated by guests who actually stayed.',
        ru: 'Лучшие оценки от гостей, которые там жили.',
        hy: 'Ամենաբարձր գնահատականները՝ այնտեղ ապրած հյուրերից։'
    },
    askKicker: { en: 'AI assistant', ru: 'ИИ-помощник', hy: 'AI օգնական' },
    askIdeas: [
        { en: 'Quiet flat in Yerevan under $50', ru: 'Тихая квартира в Ереване до 50 $', hy: 'Հանգիստ բնակարան Երևանում մինչև 50 $' },
        { en: 'House in Dilijan for 4 people', ru: 'Дом в Дилижане на 4 человек', hy: 'Տուն Դիլիջանում 4 հոգու համար' },
        { en: 'Hotel near Lake Sevan with breakfast', ru: 'Отель у Севана с завтраком', hy: 'Հյուրանոց Սևանի մոտ՝ նախաճաշով' }
    ]
};
