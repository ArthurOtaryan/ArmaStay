import { t } from './uiLocale';

export const HOME_HIGHLIGHTS = [
    {
        title: {
            en: 'Hotel rooms and entire houses',
            ru: 'Номера в отелях и дома целиком',
            hy: 'Հյուրանոցի սենյակներ և ամբողջ տներ'
        },
        description: {
            en: 'One Armenia catalog for a hotel room or a private house. Same cities, dates, and apartment sizes.',
            ru: 'Один каталог Армении: номер в отеле или частный дом. Те же города, даты и квартирность.',
            hy: 'Մեկ կատալոգ Հայաստանում՝ հյուրանոցի սենյակ կամ առանձնատուն։ Նույն քաղաքները, ամսաթվերը և սենյակների թիվը։'
        },
        to: '/rooms',
        image: 'https://images.unsplash.com/photo-1566073771259-6a8506099945?auto=format&fit=crop&w=1200&q=80'
    },
    {
        title: {
            en: 'Map of Armenia',
            ru: 'Карта Армении',
            hy: 'Հայաստանի քարտեզ'
        },
        description: {
            en: 'See listings on the Armenia map. It is the same catalog, not a separate product.',
            ru: 'Смотрите объявления на карте Армении. Это тот же каталог, а не отдельный продукт.',
            hy: 'Դիտեք հայտարարությունները Հայաստանի քարտեզի վրա։ Սա նույն կատալոգն է, ոչ թե առանձին ծառայություն։'
        },
        to: '/map',
        image: 'https://images.unsplash.com/photo-1687151421130-7e20c7800b13?auto=format&fit=crop&w=1200&q=80'
    },
    {
        title: {
            en: 'Local AI assistant',
            ru: 'Локальный AI-помощник',
            hy: 'Տեղական AI օգնական'
        },
        description: {
            en: 'Signed-in guests can ask the in-app chat about hotel rooms and houses in Armenia. It is not 24/7 human support.',
            ru: 'Вошедшие гости могут спросить в чате о номерах и домах в Армении. Это не круглосуточная поддержка человеком.',
            hy: 'Մուտք գործած հյուրերը կարող են հավելվածի չատում հարցնել հյուրանոցի սենյակների և տների մասին Հայաստանում։ Սա 24/7 մարդկային աջակցություն չէ։'
        },
        to: null,
        image: 'https://images.unsplash.com/photo-1531746790731-6c087fecd65a?auto=format&fit=crop&w=1200&q=80'
    },
    {
        title: {
            en: 'Secure card booking',
            ru: 'Оплата картой',
            hy: 'Քարտով ամրագրում'
        },
        description: {
            en: 'Pay by card through Stripe test. Checkout is always test units / Stripe USD. The catalog can show dram or rubles at today\'s online rate — display only, Stripe still charges USD.',
            ru: 'Оплата картой через Stripe test. Списание всегда test units / Stripe USD. В каталоге драмы или рубли по сегодняшнему онлайн-курсу — только показ, Stripe по-прежнему списывает USD.',
            hy: 'Վճարեք քարտով Stripe test-ով։ Գանձումը միշտ test units / Stripe USD է։ Կատալոգը կարող է դրամ կամ ռուբլի ցույց տալ այսօրվա առցանց կուրսով՝ միայն ցուցադրում, Stripe-ը շարունակում է գանձել USD։'
        },
        to: '/rooms',
        image: 'https://images.unsplash.com/photo-1563013544-824ae1b704d3?auto=format&fit=crop&w=1200&q=80'
    }
];

export function homeHighlightsText(locale = 'en') {
    return HOME_HIGHLIGHTS.map((item) => `${t(item.title, locale)} ${t(item.description, locale)}`).join(' ');
}
