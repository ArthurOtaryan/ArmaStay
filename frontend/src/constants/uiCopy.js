import { t } from './uiLocale';

function ruPlural(n, one, few, many) {
    const value = Number(n) || 0;
    const mod10 = value % 10;
    const mod100 = value % 100;
    if (mod10 === 1 && mod100 !== 11) {
        return one;
    }
    if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) {
        return few;
    }
    return many;
}

/** Guest chrome dictionary. Not a full i18n framework. */
/** 1 ночь, 2 ночи, 5 ночей, 11 ночей, 21 ночь. */
export function ruNights(n) {
    const tens = n % 100;
    if (tens >= 11 && tens <= 14) {
        return 'ночей';
    }
    return { 1: 'ночь', 2: 'ночи', 3: 'ночи', 4: 'ночи' }[n % 10] || 'ночей';
}

export const COPY = {
    nav: {
        home: { en: 'Home', ru: 'Главная', hy: 'Գլխավոր' },
        search: { en: 'Search', ru: 'Поиск', hy: 'Որոնում' },
        route: { en: 'Route', ru: 'Маршрут', hy: 'Երթուղի' },
        myRoutes: { en: 'My routes', ru: 'Мои маршруты', hy: 'Իմ երթուղիները' },
        map: { en: 'Map', ru: 'Карта', hy: 'Քարտեզ' },
        listings: { en: 'My listings', ru: 'Мои объявления', hy: 'Իմ հայտարարությունները' },
        booking: { en: 'Find booking', ru: 'Найти бронь', hy: 'Գտնել ամրագրումը' },
        bookingShort: { en: 'Booking', ru: 'Бронь', hy: 'Ամրագրում' },
        listingsShort: { en: 'Listings', ru: 'Объявления', hy: 'Հայտեր' },
        phoneNav: { en: 'Main', ru: 'Основное', hy: 'Հիմնական' },
        chat: { en: 'AI assistant', ru: 'ИИ-помощник', hy: 'AI օգնական' },
        messages: { en: 'Messages', ru: 'Сообщения', hy: 'Հաղորդագրություններ' },
        admin: { en: 'Admin', ru: 'Админ', hy: 'Ադմին' },
        login: { en: 'Log in', ru: 'Войти', hy: 'Մուտք գործել' },
        register: { en: 'Register', ru: 'Регистрация', hy: 'Գրանցվել' },
        logout: { en: 'Log out', ru: 'Выйти', hy: 'Ելք' }
    },
    home: {
        askTitle: { en: 'Describe your trip in your own words', ru: 'Опишите поездку своими словами', hy: 'Նկարագրեք ճամփորդությունը ձեր բառերով' },
        askPlaceholder: {
            en: 'A quiet place in Yerevan at a fair price…',
            ru: 'Тихое жильё в Ереване без переплаты…',
            hy: 'Հանգիստ կացարան Երևանում՝ առանց գերավճարի…'
        },
        askButton: { en: 'Find', ru: 'Найти', hy: 'Գտնել' },
        askHint: {
            en: 'The AI assistant will answer. You need to sign in; your text will be kept.',
            ru: 'Ответит ИИ-помощник. Нужно войти, текст сохранится.',
            hy: 'Կպատասխանի ԱԲ օգնականը։ Պետք է մուտք գործել, տեքստը կպահպանվի։'
        },
        whyTitle: { en: 'Why ArmaStay', ru: 'Почему ArmaStay', hy: 'Ինչու ArmaStay' },
        whyOpen: { en: 'See it', ru: 'Посмотреть', hy: 'Դիտել' },
        welcome: { en: 'Welcome to', ru: 'Добро пожаловать в', hy: 'Բարի գալուստ' },
        tagline: {
            en: 'Find a hotel room or a house in Armenia',
            ru: 'Номер в отеле или дом в Армении',
            hy: 'Հյուրանոցի սենյակ կամ տուն Հայաստանում'
        },
        browse: { en: 'Browse stays', ru: 'Смотреть жильё', hy: 'Դիտել առաջարկները' },
        map: { en: 'Open map', ru: 'Открыть карту', hy: 'Բացել քարտեզը' },
        top: { en: 'Top rated stays', ru: 'Лучшие варианты', hy: 'Լավագույն առաջարկներ' },
        loading: { en: 'Loading stays…', ru: 'Загружаем варианты…', hy: 'Առաջարկները բեռնվում են…' },
        empty: { en: 'No rated stays yet.', ru: 'Пока нет вариантов с рейтингом.', hy: 'Գնահատված առաջարկներ դեռ չկան։' },
        error: { en: 'Could not load stays.', ru: 'Не удалось загрузить подборку.', hy: 'Չհաջողվեց բեռնել առաջարկները։' },
        retry: { en: 'Retry', ru: 'Повторить', hy: 'Կրկնել' },
        services: { en: 'What you can do here', ru: 'Что можно сделать здесь', hy: 'Ինչ կարող եք անել այստեղ' }
    },
    search: {
        sort: { en: 'Sort by', ru: 'Сортировка', hy: 'Դասավորել' },
        sortDefault: { en: 'Newest first', ru: 'Сначала новые', hy: 'Նախ նորերը' },
        sortChecked: { en: 'Checked by guests', ru: 'Проверено гостями', hy: 'Հյուրերի կողմից ստուգված' },
        sortPrice: { en: 'Price: low to high', ru: 'Цена: сначала дешевле', hy: 'Գին՝ նախ էժանները' },
        sortRating: { en: 'Rating: high to low', ru: 'Рейтинг: сначала выше', hy: 'Վարկանիշ՝ նախ բարձրերը' },
        sortCheckedHint: {
            en: 'Listings whose promises are confirmed by reviews come first. A discount cannot buy a higher place.',
            ru: 'Выше — объявления, где обещания хозяина подтверждены отзывами. Место нельзя купить скидкой.',
            hy: 'Վերևում այն հայտարարություններն են, որտեղ տանտիրոջ խոստումները հաստատված են կարծիքներով։ Տեղը հնարավոր չէ գնել զեղչով։'
        },
        newBadge: { en: 'New', ru: 'Новое', hy: 'Նոր' },
        noReviewsYet: { en: 'no reviews yet', ru: 'отзывов пока нет', hy: 'կարծիքներ դեռ չկան' },
        townAverage: {
            en: (rating) => `no reviews yet · town average ★ ${rating}`,
            ru: (rating) => `отзывов пока нет · в среднем по городу ★ ${rating}`,
            hy: (rating) => `կարծիքներ դեռ չկան · քաղաքի միջինը՝ ★ ${rating}`
        },
        checkedBadge: { en: 'Checked by guests', ru: 'Проверено гостями', hy: 'Ստուգված է հյուրերի կողմից' },
        checkedBadgeHint: {
            en: 'Reviews confirm at least two of the host’s promises, and the honesty index is 80 or higher.',
            ru: 'Отзывы подтверждают хотя бы два обещания хозяина, индекс честности — от 80.',
            hy: 'Կարծիքները հաստատում են տանտիրոջ առնվազն երկու խոստում, ազնվության ինդեքսը 80 կամ ավելի է։'
        },
        title: { en: 'Stays in Armenia', ru: 'Жильё в Армении', hy: 'Կացարան Հայաստանում' },
        filters: { en: 'Filters', ru: 'Фильтры', hy: 'Զտիչներ' },
        housing: { en: 'Housing type', ru: 'Тип жилья', hy: 'Կացարանի տեսակ' },
        kindFilter: { en: 'Hotel or house filter', ru: 'Фильтр отель или дом', hy: 'Հյուրանոց կամ տուն զտիչ' },
        all: { en: 'All', ru: 'Все', hy: 'Բոլորը' },
        hotels: { en: 'Hotels', ru: 'Отели', hy: 'Հյուրանոցներ' },
        houses: { en: 'Houses', ru: 'Дома', hy: 'Տներ' },
        guests: { en: 'Guests', ru: 'Гости', hy: 'Հյուրեր' },
        dates: { en: 'Dates', ru: 'Даты', hy: 'Ամսաթվեր' },
        size: { en: 'Rooms in the home', ru: 'Квартирность', hy: 'Սենյակների թիվ' },
        roomType: { en: 'Room type', ru: 'Тип номера', hy: 'Սենյակի տեսակ' },
        rating: { en: 'Minimum rating', ru: 'Минимальный рейтинг', hy: 'Նվազագույն գնահատական' },
        price: {
            en: (code = 'USD') => `Price (${code})`,
            ru: (code = 'USD') => `Цена (${code})`,
            hy: (code = 'USD') => `Գին (${code})`
        },
        priceMonth: {
            en: (code = 'USD') => `Month price (${code})`,
            ru: (code = 'USD') => `Цена за месяц (${code})`,
            hy: (code = 'USD') => `Ամսական գին (${code})`
        },
        pricePeriod: {
            en: 'House price period',
            ru: 'Период цены дома',
            hy: 'Տան գնի ժամանակահատված'
        },
        nightPrice: { en: 'Night', ru: 'Ночь', hy: 'Գիշեր' },
        monthPrice: { en: 'Month', ru: 'Месяц', hy: 'Ամիս' },
        monthHint: {
            en: 'Approximate house rent: nightly price × 30.',
            ru: 'Примерная аренда дома: цена за ночь × 30.',
            hy: 'Տան մոտավոր վարձը՝ գիշերային գին × 30։'
        },
        city: { en: 'City', ru: 'Город', hy: 'Քաղաք' },
        marz: { en: 'Region', ru: 'Марз', hy: 'Մարզ' },
        stay: { en: 'Stay type', ru: 'Отдых', hy: 'Հանգիստ' },
        clear: { en: 'Clear filters', ru: 'Сбросить фильтры', hy: 'Մաքրել զտիչները' },
        loading: { en: 'Loading catalog…', ru: 'Загружаем каталог…', hy: 'Կատալոգը բեռնվում է…' },
        error: { en: 'Could not load catalog.', ru: 'Не удалось загрузить каталог.', hy: 'Չհաջողվեց բեռնել կատալոգը։' },
        retry: { en: 'Retry', ru: 'Повторить', hy: 'Կրկնել' },
        emptyTitle: { en: 'Nothing matched', ru: 'Ничего не найдено', hy: 'Համապատասխան տարբերակ չկա' },
        emptyHintHotel: {
            en: 'Try another housing type or clear the filters.',
            ru: 'Смените тип жилья или сбросьте фильтры.',
            hy: 'Փոխեք կացարանի տեսակը կամ մաքրեք զտիչները։'
        },
        emptyHintHouse: {
            en: 'Houses have no Standard/Deluxe type. Keep Houses selected, or clear filters.',
            ru: 'У домов нет типа Standard/Deluxe. Оставьте «Дома» или сбросьте фильтры.',
            hy: 'Տները չունեն Standard/Deluxe տեսակ։ Թողեք «Տներ» կամ մաքրեք զտիչները։'
        },
        found: {
            en: (n) => (n === 1 ? '1 stay' : `${n} stays`),
            ru: (n) => `${n} ${ruPlural(n, 'вариант', 'варианта', 'вариантов')}`,
            hy: (n) => `${n} առաջարկ`
        },
        submit: { en: 'Search', ru: 'Найти', hy: 'Որոնել' },
        checkIn: { en: 'Check-in', ru: 'Заезд', hy: 'Մուտքի օր' },
        checkOut: { en: 'Check-out', ru: 'Выезд', hy: 'Ելքի օր' },
        unavailableDates: {
            en: 'Grey nights are already booked or closed by the host.',
            ru: 'Серые ночи уже заняты бронью или закрыты хозяином.',
            hy: 'Մոխրագույն գիշերներն արդեն ամրագրված են կամ փակված են տիրոջ կողմից։'
        },
        adults: { en: 'Adults', ru: 'Взрослые', hy: 'Մեծահասակներ' },
        children: { en: 'Children', ru: 'Дети', hy: 'Երեխաներ' },
        any: { en: 'Any', ru: 'Любые', hy: 'Բոլորը' },
        allCities: { en: 'All cities', ru: 'Все города', hy: 'Բոլոր քաղաքները' },
        allMarzes: { en: 'All regions', ru: 'Все марзы', hy: 'Բոլոր մարզերը' },
        allTypes: { en: 'All types', ru: 'Все типы', hy: 'Բոլոր տեսակները' },
        anyRating: { en: 'Any rating', ru: 'Любой рейтинг', hy: 'Ցանկացած գնահատական' },
        stars: {
            en: (n) => `${n}+ stars`,
            ru: (n) => `${n}+ звёзд`,
            hy: (n) => `${n}+ աստղ`
        },
        minPrice: {
            en: (code = 'USD') => `Min ${code}`,
            ru: (code = 'USD') => `От ${code}`,
            hy: (code = 'USD') => `Նվազ. ${code}`
        },
        maxPrice: {
            en: (code = 'USD') => `Max ${code}`,
            ru: (code = 'USD') => `До ${code}`,
            hy: (code = 'USD') => `Առավել. ${code}`
        },
        guestCount: {
            en: (n) => (n === 1 ? '1 guest' : `${n} guests`),
            ru: (n) => `${n} ${ruPlural(n, 'гость', 'гостя', 'гостей')}`,
            hy: (n) => `${n} հյուր`
        },
        upToAdults: {
            en: (n) => `Up to ${n} ${n === 1 ? 'adult' : 'adults'}`,
            ru: (n) => `До ${n} взрослых`,
            hy: (n) => `Մինչև ${n} մեծահասակ`
        },
        upToChildren: {
            en: (n) => `Up to ${n} ${n === 1 ? 'child' : 'children'}`,
            ru: (n) => `До ${n} детей`,
            hy: (n) => `Մինչև ${n} երեխա`
        }
    },
    kind: {
        hotel: { en: 'Hotel room', ru: 'Номер в отеле', hy: 'Հյուրանոցի սենյակ' },
        house: { en: 'Entire house', ru: 'Дом целиком', hy: 'Ամբողջ տուն' }
    },
    map: {
        title: { en: 'Map of stays', ru: 'Карта жилья', hy: 'Կացարանների քարտեզ' },
        lead: {
            en: 'The same catalog as search.',
            ru: 'Тот же каталог, что и поиск.',
            hy: 'Նույն կատալոգը, ինչ որոնումը։'
        },
        type: { en: 'Type', ru: 'Тип', hy: 'Տեսակ' },
        hotelPin: { en: 'Hotel room', ru: 'Номер отеля', hy: 'Հյուրանոցի սենյակ' },
        housePin: { en: 'Entire house', ru: 'Весь дом', hy: 'Ամբողջ տուն' },
        catalog: { en: 'Open as a list', ru: 'Открыть списком', hy: 'Բացել ցանկով' },
        loading: { en: 'Loading map…', ru: 'Загружаем карту…', hy: 'Քարտեզը բեռնվում է…' },
        error: { en: 'Could not load listings.', ru: 'Не удалось загрузить объявления.', hy: 'Չհաջողվեց բեռնել հայտարարությունները։' },
        empty: {
            en: 'No listings match these filters.',
            ru: 'Нет объявлений с этими фильтрами.',
            hy: 'Այս զտիչներով հայտարարություն չկա։'
        },
        view: { en: 'View listing', ru: 'Открыть', hy: 'Բացել' }
    },
    prices: {
        button: { en: 'Event prices', ru: 'Цены на события', hy: 'Միջոցառումների գներ' },
        title: { en: 'Price suggestions for events', ru: 'Рекомендации цен на время событий', hy: 'Գնային առաջարկներ միջոցառումների համար' },
        lead: {
            en: 'Concerts and festivals nearby raise demand. These are only suggestions: a price changes for a night only after you accept it. The increase is never more than 40%.',
            ru: 'Концерты и фестивали рядом повышают спрос. Это только рекомендации: цена ночи меняется, только если вы её примете. Рост не больше 40%.',
            hy: 'Մոտակա համերգներն ու փառատոները բարձրացնում են պահանջարկը։ Սրանք միայն առաջարկներ են․ գիշերվա գինը փոխվում է միայն ձեր հաստատումից հետո։ Աճը 40%-ից ավելի չէ։'
        },
        empty: { en: 'No suggestions for the next 90 days.', ru: 'На ближайшие 90 дней рекомендаций нет.', hy: 'Առաջիկա 90 օրվա համար առաջարկներ չկան։' },
        night: { en: 'Night', ru: 'Ночь', hy: 'Գիշեր' },
        base: { en: 'Your price', ru: 'Ваша цена', hy: 'Ձեր գինը' },
        suggested: { en: 'Suggested', ru: 'Рекомендуемая', hy: 'Առաջարկվող' },
        why: { en: 'Why', ru: 'Почему', hy: 'Ինչու' },
        accept: { en: 'Accept', ru: 'Принять', hy: 'Ընդունել' },
        reject: { en: 'Reject', ru: 'Отклонить', hy: 'Մերժել' },
        acceptAll: { en: 'Accept all suggestions', ru: 'Принять все рекомендации', hy: 'Ընդունել բոլոր առաջարկները' },
        status: {
            SUGGESTED: { en: 'Suggested', ru: 'Рекомендация', hy: 'Առաջարկ' },
            ACCEPTED: { en: 'Accepted', ru: 'Принято', hy: 'Ընդունված' },
            REJECTED: { en: 'Rejected', ru: 'Отклонено', hy: 'Մերժված' },
            EXPIRED: { en: 'Expired', ru: 'Истекло', hy: 'Ժամկետանց' }
        },
        back: { en: 'Back to my listings', ru: 'К моим объявлениям', hy: 'Իմ հայտարարություններին' }
    },
    landlord: {
        title: { en: 'My listings', ru: 'Мои объявления', hy: 'Իմ հայտարարությունները' },
        subtitle: {
            en: 'Add a house or a hotel. New and edited listings stay hidden until an admin approves them. To book with this email, log out and sign in as a guest.',
            ru: 'Добавьте дом или отель. Новые и изменённые объявления скрыты, пока админ не одобрит. Чтобы бронировать с этим email, выйдите и войдите как гость.',
            hy: 'Ավելացրեք տուն կամ հյուրանոց։ Նոր և փոփոխված հայտարարությունները թաքնված են, մինչև ադմինը հաստատի։ Այս էլ․ հասցեով ամրագրելու համար դուրս եկեք և մուտք գործեք որպես հյուր։'
        },
        incoming: { en: 'Incoming bookings', ru: 'Входящие брони', hy: 'Մուտքային ամրագրումներ' },
        add: { en: 'Add listing', ru: 'Добавить объявление', hy: 'Ավելացնել հայտարարություն' },
        loading: { en: 'Loading listings…', ru: 'Загружаем объявления…', hy: 'Հայտարարությունները բեռնվում են…' },
        empty: { en: 'No listings yet.', ru: 'Пока нет объявлений.', hy: 'Դեռ հայտարարություն չկա։' },
        emptyAction: { en: 'Create the first listing', ru: 'Создать первое объявление', hy: 'Ստեղծել առաջին հայտարարությունը' },
        error: { en: 'Could not load listings.', ru: 'Не удалось загрузить объявления.', hy: 'Չհաջողվեց բեռնել հայտարարությունները։' },
        retry: { en: 'Retry', ru: 'Повторить', hy: 'Կրկնել' },
        edit: { en: 'Edit', ru: 'Изменить', hy: 'Խմբագրել' },
        calendar: { en: 'Calendar', ru: 'Календарь', hy: 'Օրացույց' },
        occupancy: { en: 'Occupancy', ru: 'Занятость', hy: 'Զբաղվածություն' },
        delete: { en: 'Delete', ru: 'Удалить', hy: 'Ջնջել' },
        rejectedNote: {
            en: 'Moderator note',
            ru: 'Комментарий модератора',
            hy: 'Մոդերատորի նշում'
        },
        count: {
            en: (n) => `${n} ${n === 1 ? 'listing' : 'listings'}`,
            ru: (n) => `${n} ${ruPlural(n, 'объявление', 'объявления', 'объявлений')}`,
            hy: (n) => `${n} հայտարարություն`
        },
        nextCheckIn: {
            en: (day) => `Next arrival ${day}`,
            ru: (day) => `Ближайший заезд ${day}`,
            hy: (day) => `Մոտակա ժամանում ${day}`
        },
        noCheckIn: {
            en: 'No upcoming arrival',
            ru: 'Ближайшего заезда нет',
            hy: 'Մոտակա ժամանում չկա'
        },
        unread: {
            en: (n) => `${n} unread`,
            ru: (n) => `Непрочитанных: ${n}`,
            hy: (n) => `${n} չկարդացված`
        }
    },
    calendar: {
        title: { en: 'Occupancy calendar', ru: 'Календарь занятости', hy: 'Զբաղվածության օրացույց' },
        subtitle: {
            en: 'Occupied nights come from bookings. You can also close nights for renovation or personal use — guests cannot book them.',
            ru: 'Занятые ночи — из броней. Можно закрыть ночи на ремонт или личное использование: гости их не забронируют.',
            hy: 'Զբաղված գիշերները գալիս են ամրագրումներից։ Կարող եք փակել գիշերներ վերանորոգման կամ անձնական օգտագործման համար․ հյուրերը չեն կարող ամրագրել։'
        },
        occupancyNote: {
            en: 'Occupancy % is booked nights ÷ days in this month. Checkout morning is free.',
            ru: 'Занятость % — забронированные ночи ÷ дни месяца. Утро выезда свободно.',
            hy: 'Զբաղվածությունը % է՝ ամրագրված գիշերներ ÷ ամսվա օրեր։ Ելքի առավոտը ազատ է։'
        },
        previous: { en: 'Previous', ru: 'Назад', hy: 'Նախորդ' },
        next: { en: 'Next', ru: 'Вперёд', hy: 'Հաջորդ' },
        occupancy: { en: 'Occupancy', ru: 'Занятость', hy: 'Զբաղվածություն' },
        occupied: { en: 'Booked', ru: 'Бронь', hy: 'Ամրագրված' },
        closed: { en: 'Closed by you', ru: 'Закрыто вами', hy: 'Փակված ձեր կողմից' },
        selected: { en: 'Selected', ru: 'Выбрано', hy: 'Ընտրված' },
        closeTitle: { en: 'Close nights', ru: 'Закрыть ночи', hy: 'Փակել գիշերները' },
        closeHint: {
            en: 'Click a free night, then the last night. Or close a whole week. Checkout morning after the last night stays bookable.',
            ru: 'Нажмите первую свободную ночь, затем последнюю. Или закройте неделю. Утро после последней ночи снова можно бронировать.',
            hy: 'Սեղմեք առաջին ազատ գիշերը, ապա վերջինը։ Կամ փակեք ամբողջ շաբաթը։ Վերջին գիշերվան հաջորդող առավոտը նորից կարելի է ամրագրել։'
        },
        reason: { en: 'Reason', ru: 'Причина', hy: 'Պատճառ' },
        renovation: { en: 'Renovation', ru: 'Капитальный ремонт', hy: 'Կապիտալ վերանորոգում' },
        maintenance: { en: 'Maintenance', ru: 'Текущий ремонт', hy: 'Ընթացիկ սպասարկում' },
        personal: { en: 'Personal use', ru: 'Личное использование', hy: 'Անձնական օգտագործում' },
        other: { en: 'Other', ru: 'Другое', hy: 'Այլ' },
        thisWeek: { en: 'This week', ru: 'Эта неделя', hy: 'Այս շաբաթ' },
        nextWeek: { en: 'Next week', ru: 'Следующая неделя', hy: 'Հաջորդ շաբաթ' },
        closeAction: { en: 'Close these nights', ru: 'Закрыть эти ночи', hy: 'Փակել այս գիշերները' },
        clear: { en: 'Clear selection', ru: 'Сбросить выбор', hy: 'Մաքրել ընտրությունը' },
        closedList: { en: 'Closures this month', ru: 'Закрытия в этом месяце', hy: 'Այս ամսվա փակումները' },
        openAction: { en: 'Open again', ru: 'Открыть снова', hy: 'Կրկին բացել' },
        emptyClosed: { en: 'No closed nights in this month.', ru: 'В этом месяце нет закрытых ночей.', hy: 'Այս ամսում փակ գիշեր չկա։' },
        pickHint: { en: 'Select free nights to close them.', ru: 'Выберите свободные ночи, чтобы закрыть их.', hy: 'Ընտրեք ազատ գիշերներ՝ փակելու համար։' },
        bookedHint: { en: 'Booked — cannot close', ru: 'Уже бронь — закрыть нельзя', hy: 'Ամրագրված է — չի կարելի փակել' },
        loading: { en: 'Loading calendar…', ru: 'Загружаем календарь…', hy: 'Օրացույցը բեռնվում է…' },
        backListings: { en: 'Back to listings', ru: 'К объявлениям', hy: 'Հայտարարություններ' },
        backRooms: { en: 'Back to rooms', ru: 'К номерам', hy: 'Սենյակներ' },
        upcoming: { en: 'Upcoming check-ins', ru: 'Ближайшие заезды', hy: 'Մոտակա մուտքեր' },
        noUpcoming: { en: 'No upcoming check-ins from today.', ru: 'С сегодня нет ближайших заездов.', hy: 'Այսօրվանից մոտակա մուտք չկա։' },
        monthStays: { en: 'Stays this month', ru: 'Проживания в этом месяце', hy: 'Այս ամսվա կացությունները' }
    },
    common: {
        loading: { en: 'Loading…', ru: 'Загрузка…', hy: 'Բեռնվում է…' },
        blockCrash: {
            en: 'This part of the page could not be shown.',
            ru: 'Эту часть страницы не удалось показать.',
            hy: 'Էջի այս մասը չհաջողվեց ցուցադրել։'
        },
        honestyFailed: {
            en: 'Could not load the check of promises against reviews. There may still be warnings.',
            ru: 'Не удалось загрузить сверку обещаний с отзывами. Предупреждения могут быть.',
            hy: 'Չհաջողվեց բեռնել խոստումների և կարծիքների համեմատությունը։ Հնարավոր է՝ նախազգուշացումներ կան։'
        },
        eventsFailed: {
            en: 'Could not load events. Without a linked event, event protection does not apply to the booking.',
            ru: 'Не удалось загрузить события. Без привязки к событию защита на бронь не действует.',
            hy: 'Չհաջողվեց բեռնել միջոցառումները։ Առանց կապված միջոցառման պաշտպանությունը ամրագրման վրա չի գործում։'
        },
        disputesFailed: {
            en: 'Could not load reviews you can dispute.',
            ru: 'Не удалось загрузить отзывы, которые можно оспорить.',
            hy: 'Չհաջողվեց բեռնել կարծիքները, որոնք կարող եք վիճարկել։'
        },
        priceCheckFailed: {
            en: 'Could not check the price.',
            ru: 'Не удалось проверить цену.',
            hy: 'Չհաջողվեց ստուգել գինը։'
        },
        summaryFailed: {
            en: 'Could not load the review summary.',
            ru: 'Не удалось загрузить сводку отзывов.',
            hy: 'Չհաջողվեց բեռնել կարծիքների ամփոփումը։'
        },
        crashTitle: { en: 'Something went wrong on this page.', ru: 'На этой странице что-то пошло не так.', hy: 'Այս էջում ինչ-որ բան սխալ գնաց։' },
        crashHint: {
            en: 'The rest of the site still works. Reload the page or go back to the home page.',
            ru: 'Остальной сайт работает. Обновите страницу или вернитесь на главную.',
            hy: 'Կայքի մնացած մասն աշխատում է։ Թարմացրեք էջը կամ վերադարձեք գլխավոր էջ։'
        },
        reload: { en: 'Reload page', ru: 'Обновить страницу', hy: 'Թարմացնել էջը' },
        home: { en: 'Home page', ru: 'На главную', hy: 'Գլխավոր էջ' },
        retry: { en: 'Retry', ru: 'Повторить', hy: 'Կրկնել' },
        back: { en: 'Back', ru: 'Назад', hy: 'Հետ' },
        cancel: { en: 'Cancel', ru: 'Отмена', hy: 'Չեղարկել' },
        save: { en: 'Save', ru: 'Сохранить', hy: 'Պահպանել' },
        delete: { en: 'Delete', ru: 'Удалить', hy: 'Ջնջել' },
        edit: { en: 'Edit', ru: 'Изменить', hy: 'Խմբագրել' },
        email: { en: 'Email', ru: 'Email', hy: 'Էլ․ փոստ' },
        phone: { en: 'Phone', ru: 'Телефон', hy: 'Հեռախոս' },
        address: { en: 'Address', ru: 'Адрес', hy: 'Հասցե' },
        name: { en: 'Name', ru: 'Имя', hy: 'Անուն' },
        guest: { en: 'Guest', ru: 'Гость', hy: 'Հյուր' },
        host: { en: 'Host', ru: 'Хозяин', hy: 'Հյուրընկալող' },
        status: { en: 'Status', ru: 'Статус', hy: 'Կարգավիճակ' },
        code: { en: 'Code', ru: 'Код', hy: 'Կոդ' },
        listing: { en: 'Listing', ru: 'Объявление', hy: 'Հայտարարություն' },
        total: { en: 'Total', ru: 'Итого', hy: 'Ընդամենը' },
        language: { en: 'Language', ru: 'Язык', hy: 'Լեզու' },
        openMenu: { en: 'Open menu', ru: 'Открыть меню', hy: 'Բացել ընտրացանկը' },
        closeMenu: { en: 'Close menu', ru: 'Закрыть меню', hy: 'Փակել ընտրացանկը' },
        profile: { en: 'Profile', ru: 'Профиль', hy: 'Պրոֆիլ' },
        perNight: { en: 'per night', ru: 'за ночь', hy: 'գիշերը' },
        pricesAre: {
            en: (caption) => `Prices are ${caption}.`,
            ru: (caption) => `Цены — ${caption}.`,
            hy: (caption) => `Գները՝ ${caption}։`
        },
        brandTagline: {
            en: 'Hotels and homes across Armenia',
            ru: 'Отели и дома по всей Армении',
            hy: 'Հյուրանոցներ և տներ ամբողջ Հայաստանում'
        },
        brandAddress: { en: 'Yerevan, Armenia', ru: 'Ереван, Армения', hy: 'Երևան, Հայաստան' }
    },
    footer: {
        links: { en: 'Quick Links', ru: 'Ссылки', hy: 'Հղումներ' },
        contact: { en: 'Contact Us', ru: 'Контакты', hy: 'Կապ' },
        rooms: { en: 'Rooms', ru: 'Номера', hy: 'Սենյակներ' }
    },
    auth: {
        welcome: { en: 'Welcome to', ru: 'Добро пожаловать в', hy: 'Բարի գալուստ' },
        guestLead: {
            en: 'Sign in as Guest to search and book stays',
            ru: 'Войдите как гость, чтобы искать и бронировать жильё',
            hy: 'Մուտք գործեք որպես հյուր՝ կացարան որոնելու և ամրագրելու համար'
        },
        hostLead: {
            en: 'Sign in as Host to manage your listings',
            ru: 'Войдите как хозяин, чтобы управлять объявлениями',
            hy: 'Մուտք գործեք որպես հյուրընկալող՝ հայտարարությունները կառավարելու համար'
        },
        guestBook: { en: 'Book approved stays', ru: 'Бронируйте одобренное жильё', hy: 'Ամրագրեք հաստատված կացարան' },
        hostManage: { en: 'Manage your listings', ru: 'Управляйте объявлениями', hy: 'Կառավարեք հայտարարությունները' },
        email: { en: 'Email address', ru: 'Email', hy: 'Էլ․ հասցե' },
        password: { en: 'Password', ru: 'Пароль', hy: 'Գաղտնաբառ' },
        forgot: { en: 'Forgot Password?', ru: 'Забыли пароль?', hy: 'Մոռացե՞լ եք գաղտնաբառը' },
        signGuest: { en: 'Sign in as Guest', ru: 'Войти как гость', hy: 'Մուտք որպես հյուր' },
        signHost: { en: 'Sign in as Host', ru: 'Войти как хозяин', hy: 'Մուտք որպես հյուրընկալող' },
        noAccount: { en: "Don't have an account?", ru: 'Нет аккаунта?', hy: 'Հաշիվ չունե՞ք' },
        fillAll: { en: 'Please fill in all fields', ru: 'Заполните все поля', hy: 'Լրացրեք բոլոր դաշտերը' },
        failed: { en: 'Login failed', ru: 'Не удалось войти', hy: 'Չհաջողվեց մուտք գործել' },
        create: { en: 'Create Account', ru: 'Создать аккаунт', hy: 'Ստեղծել հաշիվ' },
        joinGuest: {
            en: (brand) => `Join ${brand} to search and book stays`,
            ru: (brand) => `Присоединитесь к ${brand}, чтобы искать и бронировать жильё`,
            hy: (brand) => `Միացեք ${brand}-ին՝ կացարան որոնելու և ամրագրելու համար`
        },
        joinHost: {
            en: 'List your house or hotel. You can later sign in as Guest with the same email.',
            ru: 'Разместите дом или отель. Позже можно войти как гость с тем же email.',
            hy: 'Տեղադրեք տուն կամ հյուրանոց։ Ավելի ուշ կարող եք մուտք գործել որպես հյուր նույն էլ․ հասցեով։'
        },
        guestSearch: { en: 'Search and book approved stays', ru: 'Ищите и бронируйте одобренное жильё', hy: 'Որոնեք և ամրագրեք հաստատված կացարան' },
        hostList: { en: 'List a house or hotel', ru: 'Разместите дом или отель', hy: 'Տեղադրեք տուն կամ հյուրանոց' },
        firstName: { en: 'First Name', ru: 'Имя', hy: 'Անուն' },
        lastName: { en: 'Last Name', ru: 'Фамилия', hy: 'Ազգանուն' },
        phoneNumber: { en: 'Phone Number', ru: 'Телефон', hy: 'Հեռախոսահամար' },
        country: { en: 'Select country', ru: 'Выберите страну', hy: 'Ընտրեք երկիրը' },
        createGuest: { en: 'Create Account', ru: 'Создать аккаунт', hy: 'Ստեղծել հաշիվ' },
        createHost: { en: 'Create host account', ru: 'Создать аккаунт хозяина', hy: 'Ստեղծել հյուրընկալողի հաշիվ' },
        haveAccount: { en: 'Already have an account?', ru: 'Уже есть аккаунт?', hy: 'Արդեն հաշիվ ունե՞ք' },
        signHere: { en: 'Sign in here', ru: 'Войти', hy: 'Մուտք գործել' },
        firstRequired: { en: 'First name is required', ru: 'Укажите имя', hy: 'Անունը պարտադիր է' },
        lastRequired: { en: 'Last name is required', ru: 'Укажите фамилию', hy: 'Ազգանունը պարտադիր է' },
        emailRequired: { en: 'Email is required', ru: 'Укажите email', hy: 'Էլ․ հասցեն պարտադիր է' },
        emailInvalid: { en: 'Please enter a valid email address', ru: 'Введите корректный email', hy: 'Մուտքագրեք ճիշտ էլ․ հասցե' },
        passwordRequired: { en: 'Password is required', ru: 'Укажите пароль', hy: 'Գաղտնաբառը պարտադիր է' },
        passwordShort: { en: 'Password must be at least 8 characters long', ru: 'Пароль не короче 8 символов', hy: 'Գաղտնաբառը առնվազն 8 նիշ' },
        passwordMismatch: { en: 'The two passwords do not match. Type the same password again.', ru: 'Пароли не совпадают. Введите один и тот же пароль ещё раз.', hy: 'Գաղտնաբառերը չեն համընկնում։ Նույն գաղտնաբառը մուտքագրեք կրկին։' },
        repeatPassword: { en: 'Repeat password', ru: 'Повторите пароль', hy: 'Կրկնեք գաղտնաբառը' },
        phoneArmeniaLong: { en: 'An Armenian number is 8 digits. You entered more.', ru: 'Армянский номер — 8 цифр. Вы ввели больше.', hy: 'Հայկական համարը 8 նիշ է։ Դուք ավելին եք մուտքագրել։' },
        phoneArmeniaShort: { en: 'An Armenian number is exactly 8 digits. You entered fewer.', ru: 'Армянский номер — ровно 8 цифр. Вы ввели меньше.', hy: 'Հայկական համարը ուղիղ 8 նիշ է։ Դուք ավելի քիչ եք մուտքագրել։' },
        phoneTooLong: { en: 'This country uses at most {n} digits. Your number is longer.', ru: 'Для этой страны не больше {n} цифр. Номер длиннее.', hy: 'Այս երկրի համար առավելագույնը {n} նիշ է։ Համարն ավելի երկար է։' },
        wrongPassword: { en: 'Wrong email or password.', ru: 'Неверная почта или пароль.', hy: 'Սխալ էլ․ հասցե կամ գաղտնաբառ։' },
        tooManyLogins: { en: 'Too many tries. Wait a bit, then sign in again.', ru: 'Слишком много попыток. Подождите и войдите снова.', hy: 'Չափից շատ փորձեր։ Սպասեք և նորից մտեք։' },
        countryRequired: { en: 'Please select a country code', ru: 'Выберите код страны', hy: 'Ընտրեք երկրի կոդը' },
        phoneRequired: { en: 'Phone number is required', ru: 'Укажите телефон', hy: 'Հեռախոսահամարը պարտադիր է' },
        phoneDigits: { en: 'Phone number should contain only digits', ru: 'Телефон только из цифр', hy: 'Հեռախոսահամարը պետք է լինի միայն թվեր' },
        captcha: { en: 'Please complete the reCAPTCHA verification', ru: 'Пройдите проверку reCAPTCHA', hy: 'Անցեք reCAPTCHA ստուգումը' },
        hostCreated: { en: 'Host account created. Sign in to add your listing.', ru: 'Аккаунт хозяина создан. Войдите, чтобы добавить объявление.', hy: 'Հյուրընկալողի հաշիվը ստեղծված է։ Մուտք գործեք հայտարարություն ավելացնելու համար։' },
        guestCreated: { en: 'Registration successful! Redirecting to login...', ru: 'Регистрация успешна. Переходим ко входу…', hy: 'Գրանցումն հաջողվեց։ Տեղափոխվում ենք մուտքի էջ…' },
        signInIfExists: {
            en: 'If this email is new, the account is ready. If you already registered, sign in with your existing password.',
            ru: 'Если почта новая, аккаунт создан. Если вы уже регистрировались, войдите старым паролем.',
            hy: 'Եթե փոստը նոր է, հաշիվը պատրաստ է։ Եթե արդեն գրանցվել եք, մտեք հին գաղտնաբառով։'
        },
        registerFailed: { en: 'Registration failed. Please check your information and try again.', ru: 'Регистрация не удалась. Проверьте данные.', hy: 'Գրանցումը չհաջողվեց։ Ստուգեք տվյալները։' },
        network: { en: 'Network error occurred. Please check your internet connection and try again.', ru: 'Сетевая ошибка. Проверьте интернет и попробуйте снова.', hy: 'Ցանցային սխալ։ Ստուգեք ինտերնետը և կրկին փորձեք։' },
        resetTitle: { en: 'Reset Password', ru: 'Сброс пароля', hy: 'Գաղտնաբառի վերականգնում' },
        resetStep1: { en: 'Enter your email to receive a verification code', ru: 'Укажите email, чтобы получить код', hy: 'Մուտքագրեք էլ․ հասցեն՝ կոդ ստանալու համար' },
        resetStep2: { en: 'Enter the verification code sent to your email', ru: 'Введите код из письма', hy: 'Մուտքագրեք էլ․ նամակով ուղարկված կոդը' },
        resetStep3: { en: 'Enter your new password', ru: 'Введите новый пароль', hy: 'Մուտքագրեք նոր գաղտնաբառը' },
        sendCode: { en: 'Send Verification Code', ru: 'Отправить код', hy: 'Ուղարկել կոդը' },
        verifyCode: { en: 'Verify Code', ru: 'Подтвердить код', hy: 'Հաստատել կոդը' },
        resetAction: { en: 'Reset Password', ru: 'Сменить пароль', hy: 'Փոխել գաղտնաբառը' },
        enterEmail: { en: 'Please enter your email address', ru: 'Укажите email', hy: 'Մուտքագրեք էլ․ հասցեն' },
        enterCode: { en: 'Please enter the verification code', ru: 'Введите код', hy: 'Մուտքագրեք կոդը' },
        codeSent: { en: 'Verification code has been sent to your email', ru: 'Код отправлен на email', hy: 'Կոդն ուղարկվել է էլ․ հասցեին' },
        codeOk: { en: 'Code verified successfully', ru: 'Код подтверждён', hy: 'Կոդը հաստատված է' },
        codeBad: { en: 'Invalid verification code', ru: 'Неверный код', hy: 'Սխալ կոդ' },
        sendFailed: { en: 'Failed to send verification code', ru: 'Не удалось отправить код', hy: 'Չհաջողվեց ուղարկել կոդը' },
        mismatch: { en: 'Passwords do not match', ru: 'Пароли не совпадают', hy: 'Գաղտնաբառերը չեն համընկնում' },
        resetOk: { en: 'Password has been reset successfully', ru: 'Пароль успешно изменён', hy: 'Գաղտնաբառը փոխված է' },
        resetFailed: { en: 'Failed to reset password', ru: 'Не удалось сменить пароль', hy: 'Չհաջողվեց փոխել գաղտնաբառը' },
        remember: { en: 'Remember your password?', ru: 'Вспомнили пароль?', hy: 'Հիշեցի՞ք գաղտնաբառը' },
        signIn: { en: 'Sign in', ru: 'Войти', hy: 'Մուտք գործել' },
        newPassword: { en: 'Enter new password', ru: 'Новый пароль', hy: 'Նոր գաղտնաբառ' },
        confirmPassword: { en: 'Confirm new password', ru: 'Повторите пароль', hy: 'Կրկնեք գաղտնաբառը' },
        emailPlaceholder: { en: 'Enter your email', ru: 'Ваш email', hy: 'Ձեր էլ․ հասցեն' },
        codePlaceholder: { en: 'Enter verification code', ru: 'Код из письма', hy: 'Հաստատման կոդ' }
    },
    status: {
        PENDING_PAYMENT: { en: 'Awaiting payment', ru: 'Ожидает оплату', hy: 'Սպասում է վճարման' },
        CONFIRMED: { en: 'Confirmed', ru: 'Подтверждено', hy: 'Հաստատված' },
        CANCELLED: { en: 'Cancelled', ru: 'Отменено', hy: 'Չեղարկված' },
        PENDING: { en: 'Pending review', ru: 'На модерации', hy: 'Սպասում է ստուգման' },
        APPROVED: { en: 'Live', ru: 'Опубликовано', hy: 'Հրապարակված' },
        REJECTED: { en: 'Rejected', ru: 'Отклонено', hy: 'Մերժված' }
    },
    policy: {
        FLEXIBLE: { en: 'Flexible', ru: 'Гибкая', hy: 'Ճկուն' },
        MODERATE: { en: 'Moderate', ru: 'Умеренная', hy: 'Միջին' },
        STRICT: { en: 'Strict', ru: 'Строгая', hy: 'Խիստ' }
    },
    booking: {
        about: { en: 'About this place', ru: 'Об этом жилье', hy: 'Այս կացարանի մասին' },
        showAllPhotos: {
            en: (n) => `Show all photos (${n})`,
            ru: (n) => `Показать все фото (${n})`,
            hy: (n) => `Ցույց տալ բոլոր լուսանկարները (${n})`
        },
        closePhotos: { en: 'Close photos', ru: 'Закрыть фото', hy: 'Փակել լուսանկարները' },
        reviewsCount: {
            en: (n) => `${n} ${n === 1 ? 'review' : 'reviews'}`,
            ru: (n) => `отзывов: ${n}`,
            hy: (n) => `${n} կարծիք`
        },
        findTitle: { en: 'Find your booking', ru: 'Найти бронь', hy: 'Գտնել ամրագրումը' },
        findLead: { en: 'Enter the confirmation code from your email.', ru: 'Введите код подтверждения из письма.', hy: 'Մուտքագրեք էլ․ նամակի հաստատման կոդը։' },
        confirmation: { en: 'Confirmation code', ru: 'Код брони', hy: 'Ամրագրման կոդ' },
        searching: { en: 'Searching...', ru: 'Ищем…', hy: 'Որոնում…' },
        findAction: { en: 'Find booking', ru: 'Найти бронь', hy: 'Գտնել ամրագրումը' },
        enterCode: { en: 'Please enter your booking confirmation code', ru: 'Введите код брони', hy: 'Մուտքագրեք ամրագրման կոդը' },
        searchError: { en: 'An error occurred while searching for the booking', ru: 'Не удалось найти бронь', hy: 'Չհաջողվեց գտնել ամրագրումը' },
        cancelConfirm: {
            en: 'Cancel this booking? A paid stay is refunded to the same card according to the listing’s cancellation policy.',
            ru: 'Отменить бронь? Оплата вернётся на ту же карту по правилам отмены этого объекта.',
            hy: 'Չեղարկե՞լ ամրագրումը։ Վճարը կվերադարձվի նույն քարտին՝ այս կացարանի չեղարկման կանոնի համաձայն։'
        },
        hostCancelConfirm: {
            en: 'Cancel this guest’s booking? The guest gets a full refund and an e-mail.',
            ru: 'Отменить бронь гостя? Гостю вернётся вся сумма, он получит письмо.',
            hy: 'Չեղարկե՞լ հյուրի ամրագրումը։ Հյուրին կվերադարձվի ամբողջ գումարը և կուղարկվի նամակ։'
        },
        cancelledOk: { en: 'Booking cancelled.', ru: 'Бронь отменена.', hy: 'Ամրագրումը չեղարկված է։' },
        cancelledRefund: {
            en: 'Booking cancelled. Stripe refunded the charge to the same card.',
            ru: 'Бронь отменена. Stripe вернул списание на ту же карту.',
            hy: 'Ամրագրումը չեղարկված է։ Stripe-ը գումարը վերադարձրել է նույն քարտին։'
        },
        cancelError: { en: 'An error occurred while cancelling the booking', ru: 'Не удалось отменить бронь', hy: 'Չհաջողվեց չեղարկել ամրագրումը' },
        booking: { en: 'Booking', ru: 'Бронь', hy: 'Ամրագրում' },
        room: { en: 'Room', ru: 'Номер', hy: 'Սենյակ' },
        apartment: { en: 'Apartment', ru: 'Квартирность', hy: 'Սենյակների թիվ' },
        priceNight: { en: 'Price per night', ru: 'Цена за ночь', hy: 'Գինը գիշերը' },
        totalGuests: { en: 'Total guests', ru: 'Всего гостей', hy: 'Ընդամենը հյուրեր' },
        cancelAction: { en: 'Cancel booking', ru: 'Отменить бронь', hy: 'Չեղարկել ամրագրումը' },
        loadingRoom: { en: 'Loading room details...', ru: 'Загружаем карточку…', hy: 'Սենյակը բեռնվում է…' },
        notFound: { en: 'Room not found.', ru: 'Объект не найден.', hy: 'Կացարանը չի գտնվել։' },
        others: { en: 'Other rooms in this hotel', ru: 'Другие номера в этом отеле', hy: 'Այս հյուրանոցի այլ սենյակներ' },
        capacity: { en: 'Capacity', ru: 'Вместимость', hy: 'Տարողություն' },
        upTo: {
            en: (n) => `Up to ${n}`,
            ru: (n) => `До ${n}`,
            hy: (n) => `Մինչև ${n}`
        },
        people: {
            en: (n) => `${n} people`,
            ru: (n) => `${n} человек`,
            hy: (n) => `${n} մարդ`
        },
        rules: { en: 'House rules', ru: 'Правила дома', hy: 'Տան կանոններ' },
        minStay: {
            en: (n) => `Minimum stay: ${n} nights`,
            ru: (n) => `Минимум ночей: ${n}`,
            hy: (n) => `Նվազագույն կացություն՝ ${n} գիշեր`
        },
        checkInFrom: {
            en: (time) => `Check-in from ${time}`,
            ru: (time) => `Заезд с ${time}`,
            hy: (time) => `Մուտք՝ ${time}-ից`
        },
        checkOutBy: {
            en: (time) => `Check-out by ${time}`,
            ru: (time) => `Выезд до ${time}`,
            hy: (time) => `Ելք՝ մինչև ${time}`
        },
        cancellation: { en: 'Cancellation', ru: 'Отмена', hy: 'Չեղարկում' },
        deposit: {
            en: (amount) => `Security deposit: ${amount} (not charged in Stripe checkout)`,
            ru: (amount) => `Залог: ${amount} (в Stripe checkout не списывается)`,
            hy: (amount) => `Գրավ՝ ${amount} (Stripe checkout-ում չի գանձվում)`
        },
        location: { en: 'Location', ru: 'Расположение', hy: 'Տեղադրություն' },
        hostCannot: {
            en: 'Host accounts cannot book stays. Manage your places from My listings.',
            ru: 'Аккаунт хозяина не бронирует жильё. Управляйте объектами в «Мои объявления».',
            hy: 'Հյուրընկալողի հաշիվը չի ամրագրում։ Կառավարեք օբյեկտները «Իմ հայտարարություններում»։'
        },
        hostCannotShort: {
            en: 'Host accounts cannot book as guests.',
            ru: 'Аккаунт хозяина не бронирует как гость.',
            hy: 'Հյուրընկալողի հաշիվը չի ամրագրում որպես հյուր։'
        },
        adultsMax: {
            en: (n) => `Adults (max. ${n})`,
            ru: (n) => `Взрослые (макс. ${n})`,
            hy: (n) => `Մեծահասակներ (առավել. ${n})`
        },
        childrenMax: {
            en: (n) => `Children (max. ${n})`,
            ru: (n) => `Дети (макс. ${n})`,
            hy: (n) => `Երեխաներ (առավել. ${n})`
        },
        calculate: { en: 'Booking', ru: 'Бронь', hy: 'Ամրագրում' },
        selectDatesTotal: {
            en: 'Select dates to see how much you will pay.',
            ru: 'Выберите даты, чтобы увидеть сумму к оплате.',
            hy: 'Ընտրեք ամսաթվերը՝ վճարման գումարը տեսնելու համար։'
        },
        months: { en: 'Months', ru: 'Месяцы', hy: 'Ամիսներ' },
        rentByMonth: { en: 'Rent by months', ru: 'Арендовать месяцами', hy: 'Վարձել ամիսներով' },
        rentByNight: { en: 'Rent by nights', ru: 'Арендовать по ночам', hy: 'Վարձել գիշերով' },
        monthHint: {
            en: 'A grey month has at least one booked night, so it cannot be rented. Pick free months in a row, for example December through June.',
            ru: 'Серый месяц занят хотя бы одной ночью, его взять нельзя. Можно выбрать свободные месяцы подряд, например с декабря по июнь.',
            hy: 'Մոխրագույն ամիսը ունի առնվազն մեկ ամրագրված գիշեր, այն վերցնել չի կարելի։ Կարելի է ընտրել ազատ ամիսներ անընդմեջ, օրինակ դեկտեմբերից հունիս։'
        },
        monthGap: {
            en: 'Those months are not free all the way through. Pick a stretch with no booked month in the middle.',
            ru: 'Эти месяцы не свободны целиком: между ними есть занятый месяц.',
            hy: 'Այս ամիսներն ամբողջությամբ ազատ չեն. մեջտեղում կա զբաղված ամիս։'
        },
        nightsCount: {
            en: (n) => (n === 1 ? '1 night' : `${n} nights`),
            ru: (n) => `${n} ${ruNights(n)}`,
            hy: (n) => (n === 1 ? '1 գիշեր' : `${n} գիշեր`)
        },
        totalPrice: { en: 'Total price', ru: 'Итого', hy: 'Ընդամենը' },
        continuePay: { en: 'Continue to payment', ru: 'К оплате', hy: 'Շարունակել վճարմանը' },
        existing: { en: 'Existing Bookings', ru: 'Текущие брони', hy: 'Գործող ամրագրումներ' },
        bookingN: {
            en: (n) => `Booking ${n}`,
            ru: (n) => `Бронь ${n}`,
            hy: (n) => `Ամրագրում ${n}`
        },
        viewBook: { en: 'View/Book Now', ru: 'Смотреть / забронировать', hy: 'Դիտել / ամրագրել' },
        editRoom: { en: 'Edit Room', ru: 'Изменить номер', hy: 'Խմբագրել սենյակը' },
        prevPhoto: { en: 'Previous photo', ru: 'Предыдущее фото', hy: 'Նախորդ լուսանկար' },
        nextPhoto: { en: 'Next photo', ru: 'Следующее фото', hy: 'Հաջորդ լուսանկար' },
        photoN: {
            en: (n) => `Photo ${n}`,
            ru: (n) => `Фото ${n}`,
            hy: (n) => `Լուսանկար ${n}`
        }
    },
    payment: {
        title: { en: 'Complete your payment', ru: 'Оплата', hy: 'Վճարում' },
        lead: {
            en: (caption) => `Stripe test checkout. Prices are ${caption}. Dates are held only while you stay on this page; leaving, logging out, or waiting 15 minutes without paying frees them.`,
            ru: (caption) => `Тестовая оплата Stripe. Цены — ${caption}. Даты держатся, пока вы на этой странице; уход, выход или 15 минут без оплаты освобождают их.`,
            hy: (caption) => `Stripe test վճարում։ Գները՝ ${caption}։ Ամսաթվերը պահվում են միայն այս էջում մնալիս. դուրս գալը, ելքը կամ 15 րոպե առանց վճարման ազատում են դրանք։`
        },
        summary: { en: 'Booking Summary', ru: 'Сводка брони', hy: 'Ամրագրման ամփոփում' },
        guestsLine: {
            en: (total, adults, children) => `${total} (${adults} adults, ${children} children)`,
            ru: (total, adults, children) => `${total} (${adults} взрослых, ${children} детей)`,
            hy: (total, adults, children) => `${total} (${adults} մեծահասակ, ${children} երեխա)`
        },
        subtotal: { en: 'Stay subtotal:', ru: 'Сумма проживания:', hy: 'Կացության գումար՝' },
        discount: {
            en: (percent) => `Group discount (${percent}%):`,
            ru: (percent) => `Скидка за группу (${percent}%):`,
            hy: (percent) => `Խմբային զեղչ (${percent}%)՝`
        },
        discountNote: {
            en: (percent, minGuests) => `You have a ${percent}% discount because this booking has ${minGuests} or more guests.`,
            ru: (percent, minGuests) => `Скидка ${percent}%, потому что в брони от ${minGuests} гостей.`,
            hy: (percent, minGuests) => `${percent}% զեղչ, որովհետև ամրագրումում ${minGuests} կամ ավելի հյուր կա։`
        },
        totalAmount: { en: 'Total Amount:', ru: 'К оплате:', hy: 'Վճարման գումար՝' },
        fullName: { en: 'Full Name', ru: 'ФИО', hy: 'Անուն ազգանուն' },
        fullNamePh: { en: 'Enter your full name', ru: 'Введите ФИО', hy: 'Մուտքագրեք անուն ազգանունը' },
        card: { en: 'Card Details', ru: 'Данные карты', hy: 'Քարտի տվյալներ' },
        processing: { en: 'Processing Payment...', ru: 'Обрабатываем оплату…', hy: 'Վճարումը մշակվում է…' },
        pay: {
            en: (amount) => `Pay ${amount}`,
            ru: (amount) => `Оплатить ${amount}`,
            hy: (amount) => `Վճարել ${amount}`
        },
        missing: { en: 'Missing payment information', ru: 'Нет данных для оплаты', hy: 'Վճարման տվյալներ չկան' },
        stripeOff: { en: 'Stripe is not initialized', ru: 'Stripe не инициализирован', hy: 'Stripe-ը պատրաստ չէ' },
        expired: { en: 'Payment session expired. Please try again.', ru: 'Сессия оплаты истекла. Попробуйте снова.', hy: 'Վճարման նիստը սպառվել է։ Կրկին փորձեք։' },
        initFailed: { en: 'Failed to initialize payment', ru: 'Не удалось начать оплату', hy: 'Չհաջողվեց սկսել վճարումը' },
        payFailed: { en: 'Payment failed. Please check your card details and try again.', ru: 'Оплата не прошла. Проверьте карту.', hy: 'Վճարումը չհաջողվեց։ Ստուգեք քարտը։' },
        confirmFailed: { en: 'Payment succeeded but booking confirmation failed. Please contact support.', ru: 'Оплата прошла, но бронь не подтвердилась. Напишите в поддержку.', hy: 'Վճարումը հաջողվեց, բայց ամրագրումը չհաստատվեց։ Կապվեք աջակցության հետ։' },
        confirmFailedDetail: {
            en: (msg) => `Payment succeeded but booking confirmation failed: ${msg}`,
            ru: (msg) => `Оплата прошла, но бронь не подтвердилась: ${msg}`,
            hy: (msg) => `Վճարումը հաջողվեց, բայց ամրագրումը չհաստատվեց՝ ${msg}`
        },
        tryAgain: { en: 'Payment failed. Please try again.', ru: 'Оплата не прошла. Попробуйте снова.', hy: 'Վճարումը չհաջողվեց։ Կրկին փորձեք։' },
        confirmed: { en: 'Booking Confirmed!', ru: 'Бронь подтверждена!', hy: 'Ամրագրումը հաստատված է։' },
        thanks: {
            en: 'Thank you for your booking. A confirmation email has been sent to your email address.',
            ru: 'Спасибо за бронь. Письмо с подтверждением отправлено на ваш email.',
            hy: 'Շնորհակալություն ամրագրման համար։ Հաստատման նամակն ուղարկվել է ձեր էլ․ հասցեին։'
        },
        reference: { en: 'Booking reference', ru: 'Номер брони', hy: 'Ամրագրման համար' },
        redirect: { en: 'You will be redirected to the home page in a few seconds...', ru: 'Через несколько секунд откроется главная…', hy: 'Վայրկյաններ անց կբացվի գլխավոր էջը…' }
    },
    profile: {
        welcome: {
            en: (name) => `Welcome, ${name}`,
            ru: (name) => `Здравствуйте, ${name}`,
            hy: (name) => `Բարև, ${name}`
        },
        loading: { en: 'Loading profile...', ru: 'Загружаем профиль…', hy: 'Պրոֆիլը բեռնվում է…' },
        photoHint: { en: 'Click the photo to change it', ru: 'Нажмите на фото, чтобы сменить', hy: 'Սեղմեք լուսանկարին՝ փոխելու համար' },
        uploading: { en: 'Uploading photo...', ru: 'Загружаем фото…', hy: 'Լուսանկարը բեռնվում է…' },
        edit: { en: 'Edit profile', ru: 'Изменить профиль', hy: 'Խմբագրել պրոֆիլը' },
        history: { en: 'Booking history', ru: 'История броней', hy: 'Ամրագրումների պատմություն' },
        incoming: { en: 'Bookings for your listings', ru: 'Брони на ваши объявления', hy: 'Ձեր հայտարարությունների ամրագրումները' },
        noBookings: { en: 'No bookings yet.', ru: 'Пока нет броней.', hy: 'Դեռ ամրագրում չկա։' },
        noIncoming: { en: 'No bookings for your listings yet.', ru: 'На ваши объявления пока нет броней.', hy: 'Ձեր հայտարարություններին դեռ ամրագրում չկա։' },
        photoType: { en: 'Only JPEG, PNG and WebP images are allowed', ru: 'Только JPEG, PNG и WebP', hy: 'Միայն JPEG, PNG և WebP' },
        photoFail: { en: 'Could not update photo', ru: 'Не удалось обновить фото', hy: 'Չհաջողվեց թարմացնել լուսանկարը' },
        deleteAsk: { en: 'Are you sure you want to delete your account? This action cannot be undone.', ru: 'Удалить аккаунт? Это нельзя отменить.', hy: 'Ջնջե՞լ հաշիվը։ Սա հետ չի բերվի։' },
        deleted: { en: 'Profile deleted successfully', ru: 'Профиль удалён', hy: 'Պրոֆիլը ջնջված է' },
        deleteFail: { en: 'Failed to delete profile', ru: 'Не удалось удалить профиль', hy: 'Չհաջողվեց ջնջել պրոֆիլը' },
        photoUpdated: { en: 'Photo updated', ru: 'Фото обновлено', hy: 'Լուսանկարը թարմացված է' },
        deleteProfile: { en: 'Delete profile', ru: 'Удалить профиль', hy: 'Ջնջել պրոֆիլը' }
    },
    chat: {
        title: { en: 'ArmaStay AI', ru: 'ИИ-помощник ArmaStay', hy: 'ArmaStay AI օգնական' },
        lead: {
            en: 'Ask about hotels and homes by city, price, rating, and dates.',
            ru: 'Спросите про отели и дома по городу, цене, рейтингу и датам.',
            hy: 'Հարցրեք հյուրանոցների և տների մասին ըստ քաղաքի, գնի, գնահատականի և ամսաթվերի։'
        },
        privacy: {
            en: 'Messages are sent to an external AI service to answer you. Do not share passwords or card details.',
            ru: 'Сообщения передаются внешнему ИИ-сервису для ответа. Не указывайте пароли и данные карт.',
            hy: 'Հաղորդագրությունները պատասխանի համար ուղարկվում են արտաքին AI ծառայության։ Մի նշեք գաղտնաբառեր կամ քարտի տվյալներ։'
        },
        newConv: { en: 'New conversation', ru: 'Новый диалог', hy: 'Նոր զրույց' },
        emptyConv: { en: 'No conversations yet.', ru: 'Пока нет диалогов.', hy: 'Դեռ զրույց չկա։' },
        conversationN: {
            en: (n) => `Conversation #${n}`,
            ru: (n) => `Диалог №${n}`,
            hy: (n) => `Զրույց #${n}`
        },
        hint: {
            en: 'Start with something like: Find Deluxe in Yerevan under 200 with a good rating.',
            ru: 'Например: Найди делюкс в Ереване до 200 с хорошим рейтингом.',
            hy: 'Օրինակ՝ Գտիր դելյուքս Երևանում մինչև 200՝ լավ գնահատականով։'
        },
        you: { en: 'You', ru: 'Вы', hy: 'Դուք' },
        assistant: { en: 'Assistant', ru: 'Помощник', hy: 'Օգնական' },
        thinking: { en: 'Thinking...', ru: 'Думаю…', hy: 'Մտածում եմ…' },
        placeholder: { en: 'Type your message...', ru: 'Напишите сообщение…', hy: 'Գրեք հաղորդագրություն…' },
        send: { en: 'Send', ru: 'Отправить', hy: 'Ուղարկել' },
        open: { en: 'Open AI chat', ru: 'Открыть AI-чат', hy: 'Բացել AI չատը' },
        full: { en: 'Open full chat', ru: 'Открыть полный чат', hy: 'Բացել ամբողջ չատը' },
        widgetHint: {
            en: 'Ask me in Armenian, Russian or English.',
            ru: 'Пишите по-армянски, по-русски или по-английски.',
            hy: 'Հարցրեք հայերեն, ռուսերեն կամ անգլերեն։'
        },
        openRoom: { en: 'Open room', ru: 'Открыть номер', hy: 'Բացել սենյակը' },
        backToList: { en: 'Conversations', ru: 'Диалоги', hy: 'Զրույցներ' }
    },
    messages: {
        title: { en: 'Messages', ru: 'Сообщения', hy: 'Հաղորդագրություններ' },
        leadGuest: {
            en: 'Conversations with hosts about a stay.',
            ru: 'Переписка с арендодателями по жилью.',
            hy: 'Զրույցներ տանտերերի հետ կացարանի մասին։'
        },
        leadHost: {
            en: 'Conversations with guests about your listings.',
            ru: 'Переписка с гостями по вашим объявлениям.',
            hy: 'Զրույցներ հյուրերի հետ ձեր հայտարարությունների մասին։'
        },
        emptyGuest: {
            en: 'No conversations yet. Open a stay and write to the host.',
            ru: 'Пока нет разговоров. Откройте жильё и напишите арендодателю.',
            hy: 'Դեռ զրույց չկա։ Բացեք կացարանը և գրեք տանտիրոջը։'
        },
        emptyHost: {
            en: 'When a guest writes about your listing, the conversation appears here.',
            ru: 'Когда гость напишет по объявлению, разговор появится здесь.',
            hy: 'Երբ հյուրը գրի հայտարարության մասին, զրույցը կհայտնվի այստեղ։'
        },
        emptyThreadGuest: {
            en: 'Ask about dates, the house, or arrival. The host will see it here.',
            ru: 'Спросите про даты, дом или заезд. Арендодатель увидит это здесь.',
            hy: 'Հարցրեք ամսաթվերի, տան կամ ժամանման մասին։ Տանտերը կտեսնի այստեղ։'
        },
        emptyThreadHost: {
            en: 'Reply to the guest in this conversation.',
            ru: 'Ответьте гостю в этом разговоре.',
            hy: 'Պատասխանեք հյուրին այս զրույցում։'
        },
        pick: {
            en: 'Choose a conversation on the left.',
            ru: 'Выберите разговор слева.',
            hy: 'Ընտրեք զրույցը ձախից։'
        },
        writeHost: { en: 'Message the host', ru: 'Написать арендодателю', hy: 'Գրել տանտիրոջը' },
        you: { en: 'You', ru: 'Вы', hy: 'Դուք' },
        placeholder: { en: 'Type your message...', ru: 'Напишите сообщение…', hy: 'Գրեք հաղորդագրություն…' },
        send: { en: 'Send', ru: 'Отправить', hy: 'Ուղարկել' },
        backToList: { en: 'Messages', ru: 'Сообщения', hy: 'Հաղորդագրություններ' },
        openListing: { en: 'Open listing', ru: 'Открыть жильё', hy: 'Բացել հայտարարությունը' },
        unread: {
            en: (n) => `${n} unread`,
            ru: (n) => `Непрочитанных: ${n}`,
            hy: (n) => `${n} չկարդացված`
        },
        eventNote: {
            CANCELLED_PROTECTED: {
                en: (code, title) => `${code} · 🛡 The event “${title}” was cancelled. The booking is protected: choose a full refund or keep it in My bookings.`,
                ru: (code, title) => `${code} · 🛡 Событие «${title}» отменено. Бронь защищена: в «Мои брони» можно выбрать полный возврат или оставить её.`,
                hy: (code, title) => `${code} · 🛡 «${title}» միջոցառումը չեղարկվել է։ Ամրագրումը պաշտպանված է․ «Իմ ամրագրումներ»-ում ընտրեք ամբողջական վերադարձ կամ թողեք այն։`
            },
            CANCELLED_UNPROTECTED: {
                en: (code, title) => `${code} · The event “${title}” was cancelled. The usual cancellation policy applies.`,
                ru: (code, title) => `${code} · Событие «${title}» отменено. Действует обычная политика отмены.`,
                hy: (code, title) => `${code} · «${title}» միջոցառումը չեղարկվել է։ Գործում է սովորական չեղարկման քաղաքականությունը։`
            },
            REFUNDED: {
                en: (code, title) => `${code} · 🛡 Cancelled with a full refund: the event “${title}” was cancelled.`,
                ru: (code, title) => `${code} · 🛡 Отменено с полным возвратом: событие «${title}» отменено.`,
                hy: (code, title) => `${code} · 🛡 Չեղարկված է ամբողջական վերադարձով․ «${title}» միջոցառումը չեղարկվել է։`
            },
            MOVED: {
                en: (code, title, checkIn, checkOut) => `${code} · 🛡 Moved with the event “${title}” to ${checkIn} — ${checkOut}.`,
                ru: (code, title, checkIn, checkOut) => `${code} · 🛡 Перенесено вместе с событием «${title}» на ${checkIn} — ${checkOut}.`,
                hy: (code, title, checkIn, checkOut) => `${code} · 🛡 Տեղափոխվել է «${title}» միջոցառման հետ՝ ${checkIn} — ${checkOut}։`
            },
            RESCHEDULED_NO_DATES: {
                en: (code, title) => `${code} · 🛡 The event “${title}” was moved, but the listing is taken on the new dates. You can cancel with a full refund in My bookings.`,
                ru: (code, title) => `${code} · 🛡 Событие «${title}» перенесено, но жильё на новые даты занято. В «Мои брони» можно отменить с полным возвратом.`,
                hy: (code, title) => `${code} · 🛡 «${title}» միջոցառումը տեղափոխվել է, բայց նոր օրերին կացարանը զբաղված է։ «Իմ ամրագրումներ»-ում կարող եք չեղարկել ամբողջական վերադարձով։`
            },
            RESCHEDULED_UNPROTECTED: {
                en: (code, title) => `${code} · The event “${title}” was moved. The booking stays on its dates; the usual cancellation policy applies.`,
                ru: (code, title) => `${code} · Событие «${title}» перенесено. Бронь остаётся на своих датах; действует обычная политика отмены.`,
                hy: (code, title) => `${code} · «${title}» միջոցառումը տեղափոխվել է։ Ամրագրումը մնում է իր օրերին․ գործում է սովորական չեղարկման քաղաքականությունը։`
            },
            RESCHEDULED_OFFER: {
                en: (code, title, checkIn, checkOut) => `${code} · 🛡 The event “${title}” was moved. The stay can move to ${checkIn} — ${checkOut}: choose in My bookings.`,
                ru: (code, title, checkIn, checkOut) => `${code} · 🛡 Событие «${title}» перенесено. Бронь можно перенести на ${checkIn} — ${checkOut}: выберите в «Мои брони».`,
                hy: (code, title, checkIn, checkOut) => `${code} · 🛡 «${title}» միջոցառումը տեղափոխվել է։ Ամրագրումը կարելի է տեղափոխել ${checkIn} — ${checkOut}․ ընտրեք «Իմ ամրագրումներ»-ում։`
            }
        },
        stayLine: {
            en: (code, status, checkIn, checkOut) => `${code} · ${status} · ${checkIn} — ${checkOut}`,
            ru: (code, status, checkIn, checkOut) => `${code} · ${status} · ${checkIn} — ${checkOut}`,
            hy: (code, status, checkIn, checkOut) => `${code} · ${status} · ${checkIn} — ${checkOut}`
        },
        openFail: {
            en: 'Could not open the conversation',
            ru: 'Не удалось открыть переписку',
            hy: 'Չհաջողվեց բացել զրույցը'
        }
    },
    review: {
        title: { en: 'Reviews', ru: 'Отзывы', hy: 'Կարծիքներ' },
        signInToReview: { en: 'Sign in to leave a review after your stay.', ru: 'Войдите, чтобы оставить отзыв после проживания.', hy: 'Մուտք գործեք՝ կացությունից հետո կարծիք թողնելու համար։' },
        loading: { en: 'Loading reviews...', ru: 'Загружаем отзывы…', hy: 'Կարծիքները բեռնվում են…' },
        rating: { en: 'Rating:', ru: 'Оценка:', hy: 'Գնահատական՝' },
        comment: { en: 'Comment:', ru: 'Комментарий:', hy: 'Մեկնաբանություն՝' },
        placeholder: { en: 'Write your review here...', ru: 'Напишите отзыв…', hy: 'Գրեք կարծիքը…' },
        submit: { en: 'Submit Review', ru: 'Отправить отзыв', hy: 'Ուղարկել կարծիքը' },
        update: { en: 'Update Review', ru: 'Обновить отзыв', hy: 'Թարմացնել կարծիքը' },
        empty: { en: 'No reviews yet. Be the first to review this room!', ru: 'Пока нет отзывов. Напишите первый.', hy: 'Դեռ կարծիք չկա։ Գրեք առաջինը։' },
        loadFail: { en: 'Failed to load reviews', ru: 'Не удалось загрузить отзывы', hy: 'Չհաջողվեց բեռնել կարծիքները' },
        saveFail: { en: 'Failed to save review', ru: 'Не удалось сохранить отзыв', hy: 'Չհաջողվեց պահպանել կարծիքը' },
        deleteAsk: { en: 'Are you sure you want to delete this review?', ru: 'Удалить этот отзыв?', hy: 'Ջնջե՞լ այս կարծիքը' },
        added: { en: 'Review added successfully', ru: 'Отзыв добавлен', hy: 'Կարծիքն ավելացված է' },
        updated: { en: 'Review updated successfully', ru: 'Отзыв обновлён', hy: 'Կարծիքը թարմացված է' },
        deleted: { en: 'Review deleted successfully', ru: 'Отзыв удалён', hy: 'Կարծիքը ջնջված է' },
        deleteFail: { en: 'Failed to delete review', ru: 'Не удалось удалить отзыв', hy: 'Չհաջողվեց ջնջել կարծիքը' }
    },
    listing: {
        newTitle: { en: 'New listing', ru: 'Новое объявление', hy: 'Նոր հայտարարություն' },
        editTitle: { en: 'Edit listing', ru: 'Изменить объявление', hy: 'Խմբագրել հայտարարությունը' },
        newLead: {
            en: 'List your own house or a hotel. Guests will see it only after an admin approves it.',
            ru: 'Разместите свой дом или отель. Гости увидят его после одобрения админа.',
            hy: 'Տեղադրեք ձեր տունը կամ հյուրանոցը։ Հյուրերը կտեսնեն միայն ադմինի հաստատումից հետո։'
        },
        editLead: {
            en: 'Saving content or photos sends the listing back to pending review.',
            ru: 'Сохранение текста или фото снова отправляет объявление на модерацию.',
            hy: 'Բովանդակությունը կամ լուսանկարները պահպանելը հայտարարությունը նորից ուղարկում է ստուգման։'
        },
        coverHint: {
            en: 'Cover photo, order and set-as-cover do not require a new review.',
            ru: 'Обложка, порядок и «сделать обложкой» не требуют новой модерации.',
            hy: 'Կազմի լուսանկարը, հերթականությունը և կազմ դարձնելը նոր ստուգում չեն պահանջում։'
        },
        what: { en: 'What are you listing?', ru: 'Что вы размещаете?', hy: 'Ի՞նչ եք տեղադրում' },
        houseName: { en: 'House name', ru: 'Название дома', hy: 'Տան անուն' },
        hotelName: { en: 'Hotel name', ru: 'Название отеля', hy: 'Հյուրանոցի անուն' },
        housePh: { en: 'e.g. Garden House in Dilijan', ru: 'напр. Дом в Дилижане', hy: 'օր. այգու տուն Դիլիջանում' },
        selectType: { en: 'Select type', ru: 'Выберите тип', hy: 'Ընտրեք տեսակը' },
        otherType: { en: 'Other (specify)', ru: 'Другое (указать)', hy: 'Այլ (նշել)' },
        enterType: { en: 'Enter type', ru: 'Введите тип', hy: 'Մուտքագրեք տեսակը' },
        size: { en: 'Apartment size', ru: 'Квартирность', hy: 'Սենյակների թիվ' },
        priceNight: { en: 'Price per night (USD)', ru: 'Цена за ночь (USD)', hy: 'Գինը գիշերը (USD)' },
        description: { en: 'Description', ru: 'Описание', hy: 'Նկարագրություն' },
        descPh: {
            en: 'Describe the place, amenities, nearby landmarks',
            ru: 'Опишите место, удобства, что рядом',
            hy: 'Նկարագրեք վայրը, հարմարությունները, մոտակա վայրերը'
        },
        lookingUp: { en: 'Looking up location...', ru: 'Ищем координаты…', hy: 'Փնտրում ենք տեղը…' },
        maxAdults: { en: 'Maximum adults', ru: 'Максимум взрослых', hy: 'Առավելագույն մեծահասակներ' },
        maxChildren: { en: 'Maximum children', ru: 'Максимум детей', hy: 'Առավելագույն երեխաներ' },
        photosNow: { en: 'Current photos', ru: 'Текущие фото', hy: 'Ներկա լուսանկարներ' },
        cover: { en: 'Cover', ru: 'Обложка', hy: 'Կազմ' },
        up: { en: 'Up', ru: 'Вверх', hy: 'Վերև' },
        down: { en: 'Down', ru: 'Вниз', hy: 'Ներքև' },
        remove: { en: 'Remove', ru: 'Убрать', hy: 'Հանել' },
        addPhotos: { en: 'Add photos (max 10, JPEG/PNG/WebP)', ru: 'Добавить фото (макс. 10, JPEG/PNG/WebP)', hy: 'Ավելացնել լուսանկարներ (առավել. 10, JPEG/PNG/WebP)' },
        photos: { en: 'Photos (max 10, JPEG/PNG/WebP)', ru: 'Фото (макс. 10, JPEG/PNG/WebP)', hy: 'Լուսանկարներ (առավել. 10, JPEG/PNG/WebP)' },
        saving: { en: 'Saving...', ru: 'Сохраняем…', hy: 'Պահպանվում է…' },
        saveListing: { en: 'Save listing', ru: 'Сохранить объявление', hy: 'Պահպանել հայտարարությունը' },
        submit: { en: 'Submit for review', ru: 'Отправить на модерацию', hy: 'Ուղարկել ստուգման' },
        selected: { en: 'Selected location', ru: 'Выбранная точка', hy: 'Ընտրված վայր' },
        deleteAsk: { en: 'Delete this listing? You cannot delete a listing that already has bookings.', ru: 'Удалить объявление? Нельзя удалить объект с бронями.', hy: 'Ջնջե՞լ հայտարարությունը։ Ամրագրումներով օբյեկտը չի ջնջվում։' },
        minNights: { en: 'Minimum nights', ru: 'Минимум ночей', hy: 'Նվազագույն գիշերներ' },
        checkInTime: { en: 'Check-in time', ru: 'Время заезда', hy: 'Մուտքի ժամ' },
        checkOutTime: { en: 'Check-out time', ru: 'Время выезда', hy: 'Ելքի ժամ' },
        cancelPolicy: { en: 'Cancellation policy', ru: 'Правила отмены', hy: 'Չեղարկման կանոն' },
        deposit: { en: 'Security deposit (USD)', ru: 'Залог (USD)', hy: 'Գրավ (USD)' },
        depositHint: {
            en: 'Shown to guests. Not charged in Stripe checkout.',
            ru: 'Гости видят сумму. В Stripe checkout не списывается.',
            hy: 'Ցուցադրվում է հյուրերին։ Stripe checkout-ում չի գանձվում։'
        },
        photo: { en: 'Photo', ru: 'Фото', hy: 'Լուսանկար' },
        hotel: { en: 'Hotel', ru: 'Отель', hy: 'Հյուրանոց' },
        selectHotel: { en: 'Select a hotel', ru: 'Выберите отель', hy: 'Ընտրեք հյուրանոցը' },
        createHotel: { en: 'Create hotel first', ru: 'Сначала создайте отель', hy: 'Նախ ստեղծեք հյուրանոցը' },
        cityAuto: { en: 'City (detected in English)', ru: 'Город (определяется по-английски)', hy: 'Քաղաք (անգլերեն հայտնաբերված)' },
        addRoom: { en: 'Add Room', ru: 'Добавить номер', hy: 'Ավելացնել սենյակ' },
        addListing: { en: 'Add New Listing', ru: 'Новое объявление', hy: 'Նոր հայտարարություն' },
        updateRoom: { en: 'Update Room', ru: 'Сохранить номер', hy: 'Պահպանել սենյակը' },
        deleteRoom: { en: 'Delete Room', ru: 'Удалить номер', hy: 'Ջնջել սենյակը' },
        editRoom: { en: 'Edit Room', ru: 'Изменить номер', hy: 'Խմբագրել սենյակը' }
    },
    routes: {
        title: { en: 'Plan a route', ru: 'Спланировать маршрут', hy: 'Պլանավորել երթուղի' },
        lead: {
            en: 'Several towns, one booking: we pick the best chain of stays for your dates and budget. If one night fails, nothing is booked.',
            ru: 'Несколько городов — одна бронь: подберём лучшую цепочку жилья под даты и бюджет. Если не получится хоть одна ночь, не бронируется ничего.',
            hy: 'Մի քանի քաղաք՝ մեկ ամրագրում. կընտրենք կացարանների լավագույն շղթան ձեր օրերի և բյուջեի համար։ Եթե մեկ գիշեր չստացվի, ոչինչ չի ամրագրվի։'
        },
        stops: { en: 'Stops', ru: 'Остановки', hy: 'Կանգառներ' },
        town: { en: 'Town', ru: 'Город', hy: 'Քաղաք' },
        chooseTown: { en: 'Choose a town', ru: 'Выберите город', hy: 'Ընտրեք քաղաքը' },
        nights: { en: 'Nights', ru: 'Ночей', hy: 'Գիշեր' },
        nightsShort: { en: (n) => `${n} ${n === 1 ? 'night' : 'nights'}`, ru: (n) => `ночей: ${n}`, hy: (n) => `${n} գիշեր` },
        addStop: { en: 'Add stop', ru: 'Добавить остановку', hy: 'Ավելացնել կանգառ' },
        removeStop: { en: 'Remove stop', ru: 'Убрать остановку', hy: 'Հեռացնել կանգառը' },
        moveUp: { en: 'Move up', ru: 'Выше', hy: 'Վեր' },
        moveDown: { en: 'Move down', ru: 'Ниже', hy: 'Վար' },
        fewerNights: { en: 'One night less', ru: 'На ночь меньше', hy: 'Մեկ գիշեր պակաս' },
        moreNights: { en: 'One night more', ru: 'На ночь больше', hy: 'Մեկ գիշեր ավել' },
        start: { en: 'First night', ru: 'Первая ночь', hy: 'Առաջին գիշեր' },
        adults: { en: 'Adults', ru: 'Взрослые', hy: 'Մեծահասակներ' },
        children: { en: 'Children', ru: 'Дети', hy: 'Երեխաներ' },
        budget: { en: 'Budget for the whole trip, USD', ru: 'Бюджет на всю поездку, USD', hy: 'Բյուջե ամբողջ ճամփորդության համար, USD' },
        budgetHint: { en: 'Optional', ru: 'Необязательно', hy: 'Ըստ ցանկության' },
        kind: { en: 'Stay type', ru: 'Тип жилья', hy: 'Կացարանի տեսակ' },
        kindAny: { en: 'Any', ru: 'Любой', hy: 'Ցանկացած' },
        kindHotel: { en: 'Hotels', ru: 'Отели', hy: 'Հյուրանոցներ' },
        kindHouse: { en: 'Houses', ru: 'Дома', hy: 'Տներ' },
        plan: { en: 'Find routes', ru: 'Подобрать маршрут', hy: 'Գտնել երթուղի' },
        planning: { en: 'Looking for the best chain…', ru: 'Ищем лучшую цепочку…', hy: 'Փնտրում ենք լավագույն շղթան…' },
        tripSummary: {
            en: (stops, nights, from, to) => `${stops} stops · ${nights} nights · ${from} → ${to}`,
            ru: (stops, nights, from, to) => `остановок: ${stops} · ночей: ${nights} · ${from} → ${to}`,
            hy: (stops, nights, from, to) => `${stops} կանգառ · ${nights} գիշեր · ${from} → ${to}`
        },
        variant: { en: (n) => `Option ${n}`, ru: (n) => `Вариант ${n}`, hy: (n) => `Տարբերակ ${n}` },
        total: { en: 'Total for the route', ru: 'Итого за маршрут', hy: 'Ընդամենը երթուղու համար' },
        averageRating: { en: 'Average rating', ru: 'Средняя оценка', hy: 'Միջին գնահատական' },
        noRating: { en: 'no reviews yet', ru: 'пока без оценок', hy: 'դեռ գնահատական չկա' },
        detours: { en: 'Extra driving', ru: 'Лишние переезды', hy: 'Լրացուցիչ ճանապարհ' },
        km: { en: (n) => `${n} km`, ru: (n) => `${n} км`, hy: (n) => `${n} կմ` },
        fromPrevious: { en: (n) => `${n} km from the previous stay`, ru: (n) => `${n} км от прошлого жилья`, hy: (n) => `${n} կմ նախորդ կացարանից` },
        why: { en: 'Why this option', ru: 'Почему этот вариант', hy: 'Ինչու այս տարբերակը' },
        reason: {
            best_balance: { en: 'Best balance of price, rating and driving', ru: 'Лучшее сочетание цены, оценки и переездов', hy: 'Գնի, գնահատականի և ճանապարհի լավագույն համադրություն' },
            cheapest: { en: 'Cheapest of the options', ru: 'Самый дешёвый из вариантов', hy: 'Ամենաէժանը տարբերակներից' },
            top_rated: { en: 'Highest rated stays', ru: 'Жильё с самыми высокими оценками', hy: 'Ամենաբարձր գնահատված կացարանները' },
            no_detours: { en: 'No detours: every stay is on the way', ru: 'Без крюков: всё жильё по пути', hy: 'Առանց շեղումների. բոլոր կացարանները ճանապարհին են' },
            short_detours: { en: 'Only short detours between towns', ru: 'Только короткие крюки между городами', hy: 'Միայն կարճ շեղումներ քաղաքների միջև' },
            within_budget: { en: 'Fits your budget', ru: 'Укладывается в бюджет', hy: 'Տեղավորվում է բյուջեի մեջ' }
        },
        overBudget: {
            en: 'Nothing fits the budget — here are the best routes without it.',
            ru: 'В бюджет ничего не укладывается — вот лучшие маршруты без него.',
            hy: 'Բյուջեի մեջ ոչինչ չի տեղավորվում. ահա լավագույն երթուղիները առանց դրա։'
        },
        missingTitle: {
            en: (seq, place) => `Stop ${seq} (${place}): nothing free on these dates`,
            ru: (seq, place) => `Остановка ${seq} (${place}): на эти даты всё занято`,
            hy: (seq, place) => `Կանգառ ${seq} (${place}). այս օրերին ազատ տեղ չկա`
        },
        tryTown: { en: (town) => `Try ${town} nearby`, ru: (town) => `Попробовать ${town} рядом`, hy: (town) => `Փորձել մոտակա ${town}` },
        shift: {
            en: (days) => (days < 0 ? 'Start a day earlier' : 'Start a day later'),
            ru: (days) => (days < 0 ? 'Начать на день раньше' : 'Начать на день позже'),
            hy: (days) => (days < 0 ? 'Սկսել մեկ օր շուտ' : 'Սկսել մեկ օր ուշ')
        },
        noSuggestion: {
            en: 'No nearby town or other date works — change the stop or the nights.',
            ru: 'Ни соседний город, ни другая дата не подходят — измените остановку или ночи.',
            hy: 'Ոչ մոտակա քաղաքը, ոչ այլ օրը չեն համապատասխանում. փոխեք կանգառը կամ գիշերները։'
        },
        problem: {
            start_date_missing: { en: 'Choose the first night.', ru: 'Выберите первую ночь.', hy: 'Ընտրեք առաջին գիշերը։' },
            start_date_past: { en: 'The first night is in the past.', ru: 'Первая ночь уже прошла.', hy: 'Առաջին գիշերն անցել է։' },
            adults_invalid: { en: 'Adults: 1 to 16.', ru: 'Взрослых: от 1 до 16.', hy: 'Մեծահասակներ՝ 1-ից 16։' },
            legs_count: { en: 'A route has 2 to 6 stops.', ru: 'В маршруте от 2 до 6 остановок.', hy: 'Երթուղին ունի 2-ից 6 կանգառ։' },
            budget_invalid: { en: 'The budget must be above zero.', ru: 'Бюджет должен быть больше нуля.', hy: 'Բյուջեն պետք է զրոյից մեծ լինի։' },
            generic: { en: 'Check the stops: each needs a town and 1 to 7 nights.', ru: 'Проверьте остановки: у каждой нужен город и от 1 до 7 ночей.', hy: 'Ստուգեք կանգառները. յուրաքանչյուրին պետք է քաղաք և 1-ից 7 գիշեր։' }
        },
        failed: { en: 'Could not plan the route. Try again.', ru: 'Не удалось подобрать маршрут. Попробуйте ещё раз.', hy: 'Չհաջողվեց պլանավորել երթուղին։ Փորձեք կրկին։' },
        open: { en: 'Open', ru: 'Открыть', hy: 'Բացել' },
        describe: { en: 'Describe the trip in words', ru: 'Опишите поездку словами', hy: 'Նկարագրեք ճամփորդությունը բառերով' },
        describePlaceholder: {
            en: 'From 10 May: Yerevan 2 nights, then Dilijan 2, then Sevan 1, three of us, up to $500',
            ru: 'С 10 мая: Ереван 2 ночи, потом Дилижан 2, потом Севан 1, нас трое, до 500$',
            hy: 'Մայիսի 10-ից՝ Երևան 2 գիշեր, հետո Դիլիջան 2, Սևան 1, 3 հոգի, մինչև 500$'
        },
        fillForm: { en: 'Fill the form', ru: 'Заполнить форму', hy: 'Լրացնել ձևը' },
        reading: { en: 'Reading…', ru: 'Читаем…', hy: 'Կարդում ենք…' },
        parsed: { en: 'Done — check the stops and plan.', ru: 'Готово — проверьте остановки и подберите маршрут.', hy: 'Պատրաստ է. ստուգեք կանգառները և պլանավորեք։' },
        parseNeedsLogin: { en: 'Sign in to fill the form from text.', ru: 'Войдите, чтобы заполнить форму из текста.', hy: 'Մուտք գործեք՝ ձևը տեքստից լրացնելու համար։' },
        parseUnavailable: { en: 'Could not read the text right now — fill in the form.', ru: 'Не удалось прочитать текст — заполните форму.', hy: 'Չհաջողվեց կարդալ տեքստը. լրացրեք ձևը։' },
        unknownPlace: { en: (place) => `Unknown place: ${place}`, ru: (place) => `Неизвестное место: ${place}`, hy: (place) => `Անհայտ վայր՝ ${place}` },
        bookAll: { en: 'Book the whole route', ru: 'Забронировать весь маршрут', hy: 'Ամրագրել ամբողջ երթուղին' },
        bookAllHint: {
            en: 'We hold every stay at once. If one is taken, nothing is held and nothing is charged.',
            ru: 'Удерживаем всё жильё сразу. Если что-то занято — ничего не удерживается и ничего не списывается.',
            hy: 'Միանգամից պահում ենք բոլոր կացարանները։ Եթե մեկը զբաղված է՝ ոչինչ չի պահվում և չի գանձվում։'
        },
        holding: { en: 'Holding every stay…', ru: 'Удерживаем всё жильё…', hy: 'Պահում ենք բոլոր կացարանները…' },
        signInToBook: { en: 'Sign in to book the route', ru: 'Войдите, чтобы забронировать маршрут', hy: 'Մուտք գործեք՝ երթուղին ամրագրելու համար' },
        failedLeg: {
            en: (house, inTown) => `The ${house ? 'house' : 'room'} ${inTown} was taken — the whole route is cancelled, no money was charged.`,
            ru: (house, inTown) => `${house ? 'Дом' : 'Номер'} ${inTown} заняли — весь маршрут отменён, деньги не списаны.`,
            hy: (house, inTown) => `${inTown} ${house ? 'տունը' : 'համարը'} զբաղեցրին — ամբողջ երթուղին չեղարկվեց, գումար չի գանձվել։`
        },
        legTaken: { en: 'taken by another guest', ru: 'занято другим гостем', hy: 'զբաղեցրել է այլ հյուր' },
        legReleased: { en: 'hold released', ru: 'удержание снято', hy: 'պահումը հանված է' },
        demoTakeMiddle: {
            en: 'Demo: another guest takes the middle stop while the route is being held',
            ru: 'Демо: другой гость займёт среднюю остановку во время брони маршрута',
            hy: 'Դեմո՝ երթուղու ամրագրման ընթացքում այլ հյուր կզբաղեցնի միջին կանգառը'
        },
        failedRoute: {
            en: 'The route could not be held — nothing was held and no money was charged.',
            ru: 'Маршрут не удалось удержать — ничего не удержано и деньги не списаны.',
            hy: 'Երթուղին չհաջողվեց պահել. ոչինչ չի պահվել և գումար չի գանձվել։'
        },
        replan: { en: 'Plan again', ru: 'Перепланировать', hy: 'Կրկին պլանավորել' },
        heldTitle: { en: 'Every stay is held for you', ru: 'Всё жильё удержано за вами', hy: 'Բոլոր կացարանները պահված են ձեզ համար' },
        heldUntil: {
            en: (minutes) => `Pay within ${minutes} min — then the holds are released.`,
            ru: (minutes) => `Оплатите в течение ${minutes} мин — потом удержания снимутся.`,
            hy: (minutes) => `Վճարեք ${minutes} րոպեի ընթացքում, հետո պահումները կհանվեն։`
        },
        card: { en: 'Card', ru: 'Карта', hy: 'Քարտ' },
        payAll: { en: (amount) => `Pay ${amount} for the route`, ru: (amount) => `Оплатить ${amount} за маршрут`, hy: (amount) => `Վճարել ${amount} երթուղու համար` },
        paying: { en: 'Paying…', ru: 'Оплачиваем…', hy: 'Վճարում ենք…' },
        paymentOff: { en: 'Payments are not available right now.', ru: 'Оплата сейчас недоступна.', hy: 'Վճարումն այժմ հասանելի չէ։' },
        paymentFailed: { en: 'The payment did not go through.', ru: 'Оплата не прошла.', hy: 'Վճարումը չանցավ։' },
        refunded: {
            en: 'A stay could not be confirmed after payment — the whole amount is refunded.',
            ru: 'Жильё не удалось подтвердить после оплаты — вся сумма возвращена.',
            hy: 'Վճարումից հետո կացարանը չհաջողվեց հաստատել. ամբողջ գումարը վերադարձվեց։'
        },
        bookedTitle: { en: 'Route booked', ru: 'Маршрут забронирован', hy: 'Երթուղին ամրագրված է' },
        bookedLead: {
            en: 'One payment, every stay confirmed. Booking codes:',
            ru: 'Одна оплата — всё жильё подтверждено. Коды броней:',
            hy: 'Մեկ վճարում՝ բոլոր կացարանները հաստատված են։ Ամրագրման կոդերը՝'
        },
        myRoutes: { en: 'My routes', ru: 'Мои маршруты', hy: 'Իմ երթուղիները' },
        myRoutesEmpty: { en: 'No routes yet.', ru: 'Маршрутов пока нет.', hy: 'Դեռ երթուղիներ չկան։' },
        legFailed: {
            en: (leg) => `Stay ${leg} could not be booked, so the whole route was cancelled.`,
            ru: (leg) => `Остановку ${leg} забронировать не удалось, весь маршрут отменён.`,
            hy: (leg) => `${leg}-րդ կանգառը չհաջողվեց ամրագրել, ամբողջ երթուղին չեղարկվել է։`
        },
        notPaidInTime: {
            en: 'The route was not paid in time.',
            ru: 'Маршрут не оплатили вовремя.',
            hy: 'Երթուղին ժամանակին չի վճարվել։'
        },
        planNew: { en: 'Plan a route', ru: 'Спланировать маршрут', hy: 'Պլանավորել երթուղի' },
        routeStatus: {
            DRAFT: { en: 'Holding…', ru: 'Удерживаем…', hy: 'Պահում ենք…' },
            HOLDING: { en: 'Held, waiting for payment', ru: 'Удержано, ждёт оплаты', hy: 'Պահված է, սպասում է վճարման' },
            PAYING: { en: 'Payment in progress', ru: 'Идёт оплата', hy: 'Վճարումն ընթացքում է' },
            CONFIRMED: { en: 'Confirmed', ru: 'Подтверждён', hy: 'Հաստատված է' },
            FAILED: { en: 'Not held', ru: 'Не удержан', hy: 'Չի պահվել' },
            COMPENSATED: { en: 'Refunded', ru: 'Деньги возвращены', hy: 'Գումարը վերադարձվել է' },
            CANCELLED: { en: 'Cancelled', ru: 'Отменён', hy: 'Չեղարկված է' }
        },
        cancelAll: { en: 'Cancel the route', ru: 'Отменить маршрут', hy: 'Չեղարկել երթուղին' },
        cancelFirst: { en: 'Cancel the first stay', ru: 'Отменить первую остановку', hy: 'Չեղարկել առաջին կանգառը' },
        cancelLast: { en: 'Cancel the last stay', ru: 'Отменить последнюю остановку', hy: 'Չեղարկել վերջին կանգառը' },
        cancelWhy: {
            en: 'A middle stay cannot be cancelled on its own — you would have nowhere to sleep between two stops.',
            ru: 'Среднюю остановку отдельно отменить нельзя — между двумя остановками вам было бы негде ночевать.',
            hy: 'Միջին կանգառը առանձին չեղարկել չի կարելի. երկու կանգառների միջև գիշերելու տեղ չէր լինի։'
        },
        refundQuote: {
            en: (amount) => `Refund by each stay's cancellation policy: ${amount}.`,
            ru: (amount) => `Возврат по правилам отмены каждого жилья: ${amount}.`,
            hy: (amount) => `Վերադարձ՝ ըստ յուրաքանչյուր կացարանի չեղարկման կանոնների՝ ${amount}։`
        },
        confirmCancel: { en: 'Confirm cancellation', ru: 'Подтвердить отмену', hy: 'Հաստատել չեղարկումը' },
        keep: { en: 'Keep it', ru: 'Оставить', hy: 'Թողնել' },
        cancelled: { en: (amount) => `Cancelled. Refund: ${amount}.`, ru: (amount) => `Отменено. Возврат: ${amount}.`, hy: (amount) => `Չեղարկված է։ Վերադարձ՝ ${amount}։` },
        drive: {
            en: (time, km) => `≈ ${time} on the road · ${km} km`,
            ru: (time, km) => `≈ ${time} в пути · ${km} км`,
            hy: (time, km) => `≈ ${time} ճանապարհին · ${km} կմ`
        },
        hours: { en: (h, m) => (h ? `${h} h ${m} min` : `${m} min`), ru: (h, m) => (h ? `${h} ч ${m} мин` : `${m} мин`), hy: (h, m) => (h ? `${h} ժ ${m} ր` : `${m} ր`) },
        roadsHint: { en: 'Line along the roads: OpenStreetMap / OSRM.', ru: 'Линия по дорогам: OpenStreetMap / OSRM.', hy: 'Գիծը ճանապարհներով՝ OpenStreetMap / OSRM։' },
        noBookingYet: {
            en: 'Booking the whole route in one payment is coming next; for now you can open each stay.',
            ru: 'Бронь всего маршрута одной оплатой — следующий шаг; пока можно открыть каждое жильё.',
            hy: 'Ամբողջ երթուղու ամրագրումը մեկ վճարումով հաջորդ քայլն է. առայժմ կարող եք բացել յուրաքանչյուր կացարան։'
        }
    },
    trips: {
        title: { en: 'Let us suggest the trip', ru: 'Предложим маршрут сами', hy: 'Մենք կառաջարկենք երթուղին' },
        lead: {
            en: 'Say how many days, from when, what you like and the budget: we choose the places, nights and order. Places come from our hand-written list of Armenia, only where there are stays.',
            ru: 'Напишите, сколько дней, с какого числа, что любите и бюджет: мы выберем места, ночи и порядок. Места — из нашего справочника Армении, только там, где есть жильё.',
            hy: 'Գրեք քանի օր, որ օրից, ինչ եք սիրում և բյուջեն. մենք կընտրենք վայրերը, գիշերները և հերթականությունը։ Վայրերը մեր Հայաստանի ցուցակից են, միայն այնտեղ, որտեղ կացարան կա։'
        },
        placeholder: {
            en: '11 days in Armenia from 5 June, we love nature and monasteries, two of us, up to $1200',
            ru: 'Я 11 дней в Армении с 5 июня, люблю природу и монастыри, нас двое, до 1200$',
            hy: 'Հունիսի 5-ից 11 օր Հայաստանում, սիրում ենք բնություն և վանքեր, երկուսով ենք, մինչև 1200$'
        },
        suggest: { en: 'Suggest a trip', ru: 'Предложить маршрут', hy: 'Առաջարկել երթուղի' },
        thinking: { en: 'Choosing places…', ru: 'Подбираю места…', hy: 'Ընտրում եմ վայրերը…' },
        needsLogin: { en: 'Sign in to describe the trip in words.', ru: 'Войдите, чтобы описать поездку словами.', hy: 'Մուտք գործեք՝ ուղևորությունը բառերով նկարագրելու համար։' },
        failed: { en: 'Could not suggest a trip right now.', ru: 'Не удалось предложить маршрут.', hy: 'Չհաջողվեց երթուղի առաջարկել։' },
        noTrip: {
            en: 'No trip fits these limits. Try more hours on the road or other dates.',
            ru: 'Под эти условия маршрут не складывается. Попробуйте больше часов в дороге или другие даты.',
            hy: 'Այս պայմաններով երթուղի չի ստացվում։ Փորձեք ավելի շատ ժամ ճանապարհին կամ այլ օրեր։'
        },
        profile: {
            BALANCED: { en: 'Balanced', ru: 'Сбалансированный', hy: 'Հավասարակշռված' },
            NATURE: { en: 'Nature', ru: 'Природа', hy: 'Բնություն' },
            CULTURE: { en: 'Culture', ru: 'Культура', hy: 'Մշակույթ' }
        },
        interest: {
            NATURE: { en: 'nature', ru: 'природа', hy: 'բնություն' },
            MONASTERY: { en: 'monasteries', ru: 'монастыри', hy: 'վանքեր' },
            WINE: { en: 'wine', ru: 'вино', hy: 'գինի' },
            LAKE: { en: 'lakes', ru: 'озёра', hy: 'լճեր' },
            MOUNTAINS: { en: 'mountains', ru: 'горы', hy: 'լեռներ' },
            SKI: { en: 'skiing', ru: 'лыжи', hy: 'դահուկներ' },
            SPA: { en: 'spa', ru: 'спа', hy: 'սպա' },
            CITY: { en: 'city', ru: 'город', hy: 'քաղաք' },
            HISTORY: { en: 'history', ru: 'история', hy: 'պատմություն' },
            FOOD: { en: 'food', ru: 'кухня', hy: 'խոհանոց' }
        },
        summary: {
            en: (stops, nights, hours) => `${stops} stops, ${nights} nights, longest drive ${hours} h`,
            ru: (stops, nights, hours) => `Остановок: ${stops}, ночей: ${nights}, самый долгий переезд ${hours} ч`,
            hy: (stops, nights, hours) => `${stops} կանգառ, ${nights} գիշեր, ամենաերկար ճանապարհը՝ ${hours} ժ`
        },
        why: {
            en: (share, interests) => `${share}% of the places match what you like${interests ? ` (${interests})` : ''}; every drive is within your limit.`,
            ru: (share, interests) => `${share}% мест совпадают с тем, что вы любите${interests ? ` (${interests})` : ''}; каждый переезд в пределах вашего лимита.`,
            hy: (share, interests) => `Վայրերի ${share}%-ը համընկնում է ձեր սիրածի հետ${interests ? ` (${interests})` : ''}. յուրաքանչյուր ճանապարհ ձեր սահմանում է։`
        },
        drive: { en: (h) => `${h} h drive`, ru: (h) => `${h} ч в пути`, hy: (h) => `${h} ժ ճանապարհ` },
        back: { en: (town, h) => `back to ${town}: ${h} h`, ru: (town, h) => `обратно: ${town}, ${h} ч`, hy: (town, h) => `վերադարձ՝ ${town}, ${h} ժ` },
        lodging: { en: 'Stays for the whole trip', ru: 'Жильё на всю поездку', hy: 'Կացարան ամբողջ ուղևորության համար' },
        noLodging: {
            en: (towns) => `Nothing free in ${towns} on these dates.`,
            ru: (towns) => `На эти даты нет свободного жилья: ${towns}.`,
            hy: (towns) => `Այս օրերին ազատ կացարան չկա՝ ${towns}։`
        },
        overBudget: {
            en: (price) => `Over your budget: the cheapest stays cost ${price}.`,
            ru: (price) => `В бюджет не укладывается: самое дешёвое жильё — ${price}.`,
            hy: (price) => `Բյուջեից դուրս է. ամենաէժան կացարանը՝ ${price}։`
        },
        shorter: {
            en: (towns, nights, price) => `Without ${towns}: ${nights} nights for ${price}.`,
            ru: (towns, nights, price) => `Без остановок ${towns}: ${nights} ночей за ${price}.`,
            hy: (towns, nights, price) => `Առանց ${towns}՝ ${nights} գիշեր ${price}-ով։`
        },
        takeShorter: { en: 'Open the shorter one', ru: 'Открыть короткий', hy: 'Բացել կարճը' },
        extraNights: {
            en: 'There are fewer open places than nights: some stops are longer than usual.',
            ru: 'Открытых мест меньше, чем ночей: некоторые остановки длиннее обычного.',
            hy: 'Բաց վայրերը գիշերներից քիչ են. որոշ կանգառներ սովորականից երկար են։'
        },
        closed: {
            en: (n) => `Closed in this season and left out: ${n}.`,
            ru: (n) => `Закрыто в этот сезон и не предложено мест: ${n}.`,
            hy: (n) => `Այս եղանակին փակ և չառաջարկված վայրեր՝ ${n}։`
        },
        event: { en: 'On the way', ru: 'По пути', hy: 'Ճանապարհին' },
        choose: { en: 'Open on the map', ru: 'Открыть на карте', hy: 'Բացել քարտեզի վրա' },
        unchecked: {
            en: 'Place descriptions are hand-written and still waiting for a check.',
            ru: 'Описания мест написаны вручную и ещё ждут проверки.',
            hy: 'Վայրերի նկարագրությունները գրված են ձեռքով և դեռ սպասում են ստուգման։'
        },
        loop: { en: 'Start and finish', ru: 'Старт и финиш', hy: 'Սկիզբ և ավարտ' },
        problem: {
            start_date_missing: { en: 'From which day? Add a date, e.g. "from 5 June".', ru: 'С какого числа? Добавьте дату, например «с 5 июня».', hy: 'Որ օրից։ Ավելացրեք ամսաթիվ, օրինակ՝ «հունիսի 5-ից»։' },
            start_date_past: { en: 'The start date is in the past.', ru: 'Дата начала уже прошла.', hy: 'Սկզբի օրն արդեն անցել է։' },
            nights_missing: { en: 'How many days? E.g. "11 days".', ru: 'Сколько дней? Например, «11 дней».', hy: 'Քանի՞ օր։ Օրինակ՝ «11 օր»։' },
            nights_invalid: { en: 'A trip is 3 to 31 days.', ru: 'Поездка — от 3 до 31 дня.', hy: 'Ուղևորությունը 3-ից 31 օր է։' },
            town_unknown: { en: 'We do not know the start or finish town.', ru: 'Не знаем город старта или финиша.', hy: 'Չենք ճանաչում սկզբի կամ ավարտի քաղաքը։' },
            drive_hours_invalid: { en: 'Hours on the road: 0.5 to 10.', ru: 'Часы в дороге — от 0,5 до 10.', hy: 'Ճանապարհի ժամերը՝ 0,5-ից 10։' }
        }
    },
    protection: {
        title: { en: 'Event protection: your choice', ru: 'Защита событием: ваш выбор', hy: 'Միջոցառման պաշտպանություն․ ձեր ընտրությունը' },
        hostTitle: { en: 'Event protection on your listings', ru: 'Защита событием в ваших объявлениях', hy: 'Միջոցառման պաշտպանություն ձեր հայտարարություններում' },
        cancelled: {
            en: 'The event you travel for was cancelled.',
            ru: 'Событие, ради которого вы едете, отменено.',
            hy: 'Միջոցառումը, որի համար գալիս եք, չեղարկվել է։'
        },
        rescheduled: {
            en: (start, newIn, newOut) => newIn ? `The event was moved to ${start}. The stay can move to ${newIn} — ${newOut}.` : `The event was moved to ${start}; the listing is taken on the new dates.`,
            ru: (start, newIn, newOut) => newIn ? `Событие перенесено на ${start}. Бронь можно перенести на ${newIn} — ${newOut}.` : `Событие перенесено на ${start}; на новые даты жильё занято.`,
            hy: (start, newIn, newOut) => newIn ? `Միջոցառումը տեղափոխվել է ${start}։ Ամրագրումը կարելի է տեղափոխել ${newIn} — ${newOut}։` : `Միջոցառումը տեղափոխվել է ${start}․ նոր օրերին կացարանը զբաղված է։`
        },
        movedTo: {
            en: (start) => `The event was moved to ${start}.`,
            ru: (start) => `Событие перенесено на ${start}.`,
            hy: (start) => `Միջոցառումը տեղափոխվել է ${start}։`
        },
        refund: { en: 'Full refund', ru: 'Вернуть деньги полностью', hy: 'Ամբողջական վերադարձ' },
        keep: { en: 'Keep the booking', ru: 'Оставить бронь', hy: 'Պահել ամրագրումը' },
        move: {
            en: (newIn, newOut) => `Move to ${newIn} — ${newOut}`,
            ru: (newIn, newOut) => `Перенести на ${newIn} — ${newOut}`,
            hy: (newIn, newOut) => `Տեղափոխել ${newIn} — ${newOut}`
        },
        daysLeft: {
            en: (n, date) => `${n} day(s) left to choose (until ${date}).`,
            ru: (n, date) => `На выбор осталось дней: ${n} (до ${date}).`,
            hy: (n, date) => `Ընտրության համար մնացել է ${n} օր (մինչև ${date})։`
        },
        lastDay: { en: 'Today is the last day to choose.', ru: 'Сегодня последний день выбора.', hy: 'Այսօր ընտրության վերջին օրն է։' },
        defaultRefund: {
            en: 'Without a choice the money is refunded in full.',
            ru: 'Если не выбрать, деньги вернутся полностью.',
            hy: 'Եթե չընտրեք, գումարը ամբողջությամբ կվերադարձվի։'
        },
        hostWaiting: {
            en: (date) => `Waiting for the guest's choice until ${date}.`,
            ru: (date) => `Ждём выбора гостя до ${date}.`,
            hy: (date) => `Սպասում ենք հյուրի ընտրությանը մինչև ${date}։`
        },
        status: {
            RESOLVED_REFUND: { en: (amount) => `Cancelled with a full refund${amount ? `: ${amount}` : ''}.`, ru: (amount) => `Отменено с полным возвратом${amount ? `: ${amount}` : ''}.`, hy: (amount) => `Չեղարկված է ամբողջական վերադարձով${amount ? `․ ${amount}` : ''}։` },
            EXPIRED_REFUNDED: { en: (amount) => `No choice in time: refunded in full${amount ? ` (${amount})` : ''}.`, ru: (amount) => `Выбора не было: деньги возвращены полностью${amount ? ` (${amount})` : ''}.`, hy: (amount) => `Ընտրություն չի եղել․ ամբողջական վերադարձ${amount ? ` (${amount})` : ''}։` },
            RESOLVED_MOVED: { en: (amount, newIn, newOut) => `Moved to ${newIn} — ${newOut}${amount ? `; ${amount} returned` : ''}.`, ru: (amount, newIn, newOut) => `Перенесено на ${newIn} — ${newOut}${amount ? `; возвращено ${amount}` : ''}.`, hy: (amount, newIn, newOut) => `Տեղափոխվել է ${newIn} — ${newOut}${amount ? `․ վերադարձվել է ${amount}` : ''}։` },
            RESOLVED_KEPT: { en: 'The booking was kept.', ru: 'Бронь оставлена.', hy: 'Ամրագրումը պահպանվել է։' },
            FAILED: { en: 'The payment step did not go through; it is retried automatically.', ru: 'Платёжный шаг не прошёл; он повторяется автоматически.', hy: 'Վճարման քայլը չանցավ․ այն ավտոմատ կկրկնվի։' },
            CLOSED: { en: 'Closed without payment changes.', ru: 'Закрыто без денежных операций.', hy: 'Փակված է առանց վճարային գործողությունների։' }
        },
        done: { en: 'Done.', ru: 'Готово.', hy: 'Պատրաստ է։' },
        datesTaken: {
            en: 'Those dates were just taken; you can still get a full refund.',
            ru: 'Эти даты только что заняли; можно получить полный возврат.',
            hy: 'Այդ օրերը հենց նոր զբաղեցվեցին․ կարող եք ստանալ ամբողջական վերադարձ։'
        },
        retryLater: {
            en: 'The payment did not go through; it will be retried automatically.',
            ru: 'Платёж не прошёл; он будет повторён автоматически.',
            hy: 'Վճարումը չանցավ․ այն ավտոմատ կկրկնվի։'
        },
        failed: { en: 'Could not save your choice.', ru: 'Не удалось сохранить выбор.', hy: 'Չհաջողվեց պահպանել ընտրությունը։' },
        linked: { en: 'Linked to an event', ru: 'Привязано к событию', hy: 'Կապված է միջոցառմանը' },
        protectedMark: { en: 'protected', ru: 'защищено', hy: 'պաշտպանված' }
    },
    amenities: {
        title: { en: 'Amenities', ru: 'Удобства', hy: 'Հարմարություններ' },
        pickerHint: {
            en: 'Tick what the guest really gets. Ticked amenities are checked against guest reviews.',
            ru: 'Отметьте то, что гость действительно получит. Отмеченные удобства сверяются с отзывами гостей.',
            hy: 'Նշեք այն, ինչ հյուրն իրականում կստանա։ Նշված հարմարությունները ստուգվում են հյուրերի կարծիքներով։'
        },
        search: { en: 'Search amenities', ru: 'Поиск по удобствам', hy: 'Որոնել հարմարություններ' },
        popular: { en: 'Popular', ru: 'Популярные', hy: 'Հայտնի' },
        selected: { en: (n) => `${n} selected`, ru: (n) => `Выбрано: ${n}`, hy: (n) => `Ընտրված է՝ ${n}` },
        nothingFound: { en: 'Nothing found', ru: 'Ничего не найдено', hy: 'Ոչինչ չի գտնվել' },
        moderationNote: {
            en: 'A change of amenities sends the listing to review again.',
            ru: 'Изменение удобств снова отправит объявление на проверку.',
            hy: 'Հարմարությունների փոփոխությունը հայտարարությունը կրկին կուղարկի ստուգման։'
        },
        loadFailed: { en: 'Could not load the amenity list.', ru: 'Не удалось загрузить список удобств.', hy: 'Չհաջողվեց բեռնել հարմարությունների ցանկը։' },
        showAll: { en: (n) => `Show all ${n}`, ru: (n) => `Показать все ${n}`, hy: (n) => `Ցույց տալ բոլոր ${n}-ը` },
        hide: { en: 'Show less', ru: 'Свернуть', hy: 'Փակել' },
        none: { en: 'The host has not listed amenities yet.', ru: 'Хозяин пока не отметил удобства.', hy: 'Տանտերը դեռ չի նշել հարմարությունները։' },
        filter: { en: 'Amenities', ru: 'Удобства', hy: 'Հարմարություններ' },
        moreFilters: { en: 'More amenities', ru: 'Ещё удобства', hy: 'Այլ հարմարություններ' },
        fewerFilters: { en: 'Fewer', ru: 'Меньше', hy: 'Ավելի քիչ' },
        changesTitle: { en: 'Amenity changes since the last approval', ru: 'Изменения удобств с последнего одобрения', hy: 'Հարմարությունների փոփոխություններ վերջին հաստատումից հետո' },
        added: { en: 'Added', ru: 'Добавлено', hy: 'Ավելացված' },
        removed: { en: 'Removed', ru: 'Убрано', hy: 'Հանված' },
        changed: { en: 'Detail changed', ru: 'Изменено уточнение', hy: 'Փոխված մանրամասն' },
        noChanges: { en: 'No amenity changes.', ru: 'Удобства не менялись.', hy: 'Հարմարությունները չեն փոխվել։' },
        tickedPromise: { en: 'ticked in amenities', ru: 'отмечено в удобствах', hy: 'նշված է հարմարություններում' },
        checkedHint: {
            en: 'Checked against reviews',
            ru: 'Сверяется с отзывами',
            hy: 'Ստուգվում է կարծիքներով'
        }
    },
    eventProtection: {
        toggle: { en: 'Event protection', ru: 'Защита событием', hy: 'Միջոցառման պաշտպանություն' },
        ruleCancel: {
            en: 'If the event a guest travels for is cancelled, the guest gets a full refund, whatever the cancellation policy says.',
            ru: 'Если событие, ради которого гость едет, отменят — гость получит полный возврат, независимо от политики отмены.',
            hy: 'Եթե միջոցառումը, որի համար հյուրը գալիս է, չեղարկվի, հյուրը կստանա ամբողջական վերադարձ՝ անկախ չեղարկման քաղաքականությունից։'
        },
        ruleMove: {
            en: 'If it is moved, the booking moves to the new dates when they are free, at the price already paid: a lower price is refunded, a higher one is not charged.',
            ru: 'Если его перенесут — бронь переедет на новые даты, если они свободны, по уже оплаченной цене: если новые даты дешевле, разница вернётся гостю, если дороже — доплата не берётся.',
            hy: 'Եթե այն տեղափոխվի, ամրագրումը կտեղափոխվի նոր օրերին, եթե դրանք ազատ են, արդեն վճարված գնով․ ավելի ցածր գնի տարբերությունը կվերադարձվի, ավելի բարձրի համար հավելավճար չի գանձվի։'
        },
        ruleScope: {
            en: 'Applies only to bookings linked to an event and made while protection is on. Only an admin can mark an event as cancelled or moved.',
            ru: 'Действует только для броней, привязанных к событию и сделанных, пока защита включена. Отменённым или перенесённым событие может отметить только админ.',
            hy: 'Գործում է միայն միջոցառմանը կապված և պաշտպանության միացված ժամանակ արված ամրագրումների համար։ Միջոցառումը չեղարկված կամ տեղափոխված կարող է նշել միայն ադմինը։'
        },
        saved: { en: 'Saved. The listing stays published.', ru: 'Сохранено. Объявление остаётся опубликованным.', hy: 'Պահպանված է։ Հայտարարությունը մնում է հրապարակված։' },
        failed: { en: 'Could not save event protection.', ru: 'Не удалось сохранить защиту событием.', hy: 'Չհաջողվեց պահպանել պաշտպանությունը։' },
        afterCreate: {
            en: 'Event protection can be turned on after the listing is created.',
            ru: 'Защиту событием можно включить после создания объявления.',
            hy: 'Միջոցառման պաշտպանությունը կարելի է միացնել հայտարարությունը ստեղծելուց հետո։'
        },
        badge: { en: 'Event protection', ru: 'Защита событием', hy: 'Միջոցառման պաշտպանություն' },
        badgeHint: {
            en: 'If the event you travel for is cancelled: full refund. If it is moved: the booking moves to the new dates when they are free.',
            ru: 'Если событие, ради которого вы едете, отменят — полный возврат; если перенесут — бронь переедет на новые даты, если они свободны.',
            hy: 'Եթե միջոցառումը չեղարկվի՝ ամբողջական վերադարձ, եթե տեղափոխվի՝ ամրագրումը կտեղափոխվի նոր օրերին, եթե դրանք ազատ են։'
        },
        filter: { en: 'Only with event protection', ru: 'Только с защитой событием', hy: 'Միայն միջոցառման պաշտպանությամբ' }
    },
    eventLink: {
        title: { en: 'I am travelling for an event', ru: 'Еду на событие', hy: 'Գնում եմ միջոցառման' },
        rescheduled: { en: 'rescheduled', ru: 'перенесено', hy: 'տեղափոխված է' },
        protected: {
            en: 'Event protection: if the event is cancelled you get a full refund; if it is moved, the booking moves to the new dates when they are free.',
            ru: 'Защита событием: если событие отменят — полный возврат; если перенесут — бронь переедет на новые даты, если они свободны.',
            hy: 'Միջոցառման պաշտպանություն․ եթե միջոցառումը չեղարկվի՝ ամբողջական վերադարձ, եթե տեղափոխվի՝ ամրագրումը կտեղափոխվի նոր օրերին, եթե դրանք ազատ են։'
        },
        notProtected: {
            en: 'This listing has no event protection: if the event is cancelled, the usual cancellation policy applies.',
            ru: 'У этого жилья нет защиты событием: при отмене события действует обычная политика отмены.',
            hy: 'Այս կացարանը չունի միջոցառման պաշտպանություն․ չեղարկման դեպքում գործում է սովորական քաղաքականությունը։'
        }
    },
    priceFairness: {
        title: { en: 'Is this price usual?', ru: 'Обычная ли это цена?', hy: 'Սովորական գի՞ն է' },
        green: { en: 'Usual price', ru: 'Обычная цена', hy: 'Սովորական գին' },
        greenCheaper: {
            en: (n) => `Usual price · ${n}% cheaper than similar listings`,
            ru: (n) => `Обычная цена · на ${n}% дешевле похожих`,
            hy: (n) => `Սովորական գին · ${n}%-ով էժան նմանատիպերից`
        },
        yellow: { en: (n) => `${n}% above usual`, ru: (n) => `Выше обычного на ${n}%`, hy: (n) => `Սովորականից բարձր ${n}%-ով` },
        red: { en: (n) => `Well above usual: +${n}%`, ru: (n) => `Сильно выше обычного: +${n}%`, hy: (n) => `Սովորականից շատ բարձր՝ +${n}%` },
        why: { en: 'Why this price', ru: 'Почему такая цена', hy: 'Ինչու է այսպիսի գինը' },
        howCheaper: { en: 'How to pay less', ru: 'Как дешевле', hy: 'Ինչպես վճարել ավելի քիչ' },
        usualReason: {
            en: 'The price is in line with this listing\'s usual price and similar listings nearby.',
            ru: 'Цена соответствует обычной цене этого жилья и похожим объявлениям рядом.',
            hy: 'Գինը համապատասխանում է այս կացարանի սովորական գնին և մոտակա նմանատիպ հայտարարություններին։'
        },
        source: { en: 'Source', ru: 'Источник', hy: 'Աղբյուր' },
        demoEvent: { en: 'demo event', ru: 'демо-событие', hy: 'դեմո միջոցառում' },
        shiftDates: {
            en: (from, to, saving) => `${from} – ${to}: ${saving} less`,
            ru: (from, to, saving) => `${from} – ${to}: дешевле на ${saving}`,
            hy: (from, to, saving) => `${from} – ${to}: ${saving}-ով էժան`
        },
        similar: { en: 'Similar and cheaper for these dates', ru: 'Похожие и дешевле на эти даты', hy: 'Նմանատիպ և էժան այս օրերին' },
        kmAway: { en: (km) => `${km} km away`, ru: (km) => `${km} км отсюда`, hy: (km) => `${km} կմ այստեղից` },
        noData: {
            en: 'Not enough similar listings to compare this price.',
            ru: 'Недостаточно похожих объявлений, чтобы сравнить цену.',
            hy: 'Գինը համեմատելու համար բավարար նմանատիպ հայտարարություններ չկան։'
        },
        method: {
            en: 'Compared with this listing\'s usual price and the median of similar listings; no AI involved.',
            ru: 'Сравнение с обычной ценой этого жилья и медианой похожих объявлений; без ИИ.',
            hy: 'Համեմատություն այս կացարանի սովորական գնի և նմանատիպ հայտարարությունների մեդիանի հետ․ առանց AI-ի։'
        }
    },
    favorites: {
        add: { en: 'Save to favorites', ru: 'Сохранить в избранное', hy: 'Պահպանել նախընտրածներում' },
        remove: { en: 'Remove from favorites', ru: 'Убрать из избранного', hy: 'Հեռացնել նախընտրածներից' },
        failed: { en: 'Not saved. Please try again.', ru: 'Не получилось сохранить. Попробуйте ещё раз.', hy: 'Չհաջողվեց պահպանել։ Փորձեք կրկին։' },
        signInTitle: { en: 'Sign in to save this place', ru: 'Войдите, чтобы сохранить это жильё', hy: 'Մուտք գործեք՝ այս կացարանը պահպանելու համար' },
        signInHint: { en: 'It will be saved right after you sign in.', ru: 'Оно сохранится сразу после входа.', hy: 'Այն կպահպանվի մուտք գործելուց անմիջապես հետո։' },
        signIn: { en: 'Sign in', ru: 'Войти', hy: 'Մուտք գործել' },
        notNow: { en: 'Not now', ru: 'Не сейчас', hy: 'Ոչ հիմա' },
        savedNotice: { en: 'Saved to favorites', ru: 'Сохранено в избранное', hy: 'Պահպանված է նախընտրածներում' },
        title: { en: 'My favorites', ru: 'Моё избранное', hy: 'Իմ նախընտրածները' },
        empty: {
            en: 'Tap ❤️ on a place you like to come back to it later',
            ru: 'Нажмите ❤️ на понравившемся жилье, чтобы вернуться к нему позже',
            hy: 'Սեղմեք ❤️ ձեր հավանած կացարանի վրա, որպեսզի հետո վերադառնաք դրան'
        },
        loadFailed: { en: 'Could not load your favorites.', ru: 'Не получилось загрузить избранное.', hy: 'Չհաջողվեց բեռնել նախընտրածները։' },
        retry: { en: 'Try again', ru: 'Повторить', hy: 'Կրկնել' },
        savedOn: { en: (date) => `saved ${date}`, ru: (date) => `сохранено ${date}`, hy: (date) => `պահպանված է՝ ${date}` },
        open: { en: 'Open', ru: 'Открыть', hy: 'Բացել' },
        removeShort: { en: 'Remove', ru: 'Убрать', hy: 'Հեռացնել' },
        unavailable: { en: 'Not available now', ru: 'Сейчас недоступно', hy: 'Այժմ հասանելի չէ' },
        priceDrop: {
            en: (amount) => `−${amount} since you saved it`,
            ru: (amount) => `−${amount} с момента сохранения`,
            hy: (amount) => `−${amount}՝ պահպանելուց ի վեր`
        },
        noRating: { en: 'no ratings yet', ru: 'пока нет оценок', hy: 'դեռ գնահատական չկա' },
        addNote: { en: 'Add a note', ru: 'Добавить заметку', hy: 'Ավելացնել նշում' },
        editNote: { en: 'Edit the note', ru: 'Изменить заметку', hy: 'Փոխել նշումը' },
        notePlaceholder: {
            en: 'For example: for the summer trip with the family',
            ru: 'Например: для поездки летом с семьёй',
            hy: 'Օրինակ՝ ամռանը ընտանիքով ճամփորդության համար'
        },
        saveNote: { en: 'Save', ru: 'Сохранить', hy: 'Պահպանել' },
        cancel: { en: 'Cancel', ru: 'Отмена', hy: 'Չեղարկել' },
        sort: { en: 'Sort', ru: 'Сортировка', hy: 'Դասավորել' },
        sortSaved: { en: 'Recently saved', ru: 'Недавно сохранённые', hy: 'Վերջերս պահպանվածները' },
        sortPrice: { en: 'Price: low to high', ru: 'Цена: сначала дешевле', hy: 'Գին՝ նախ էժանները' },
        sortRating: { en: 'Rating: high to low', ru: 'Рейтинг: сначала выше', hy: 'Վարկանիշ՝ նախ բարձրերը' }
    },
    trust: {
        onlyVerified: {
            en: 'Only reviews of verified stays are taken into account.',
            ru: 'Учтены отзывы только проверенных проживаний.',
            hy: 'Հաշվի են առնվել միայն ստուգված կացությունների կարծիքները։'
        },
        notIndependent: {
            en: (count) => `Only reviews of verified stays are taken into account; reviews left out by the independence check: ${count}.`,
            ru: (count) => `Учтены отзывы только проверенных проживаний; не учтено при проверке независимости отзывов: ${count}.`,
            hy: (count) => `Հաշվի են առնվել միայն ստուգված կացությունների կարծիքները․ անկախության ստուգմամբ հաշվի չառնված կարծիքներ՝ ${count}։`
        },
        hostTitle: { en: 'Reviews behind the flags', ru: 'Отзывы, на которых держатся флаги', hy: 'Կարծիքներ, որոնց վրա հիմնված են նշումները' },
        hostLead: {
            en: 'If a review is not fair, dispute it: an admin will check it. The review stays on your page either way.',
            ru: 'Если отзыв несправедлив, оспорьте его: администратор проверит. Сам отзыв в любом случае остаётся на странице.',
            hy: 'Եթե կարծիքն արդար չէ, վիճարկեք այն․ ադմինիստրատորը կստուգի։ Կարծիքը ամեն դեպքում մնում է էջում։'
        },
        burst: {
            en: 'We noticed an unusual wave of reviews and are checking it. Until then, new warnings are not shown to guests.',
            ru: 'Замечена необычная волна отзывов, проверяем. До проверки новые предупреждения гостям не показываются.',
            hy: 'Նկատել ենք կարծիքների անսովոր ալիք և ստուգում ենք։ Մինչ այդ նոր նախազգուշացումները հյուրերին չեն ցուցադրվում։'
        },
        held: { en: 'Waiting for the check', ru: 'Ждут проверки', hy: 'Սպասում են ստուգման' },
        dispute: { en: 'Dispute', ru: 'Оспорить', hy: 'Վիճարկել' },
        disputeText: { en: 'Why is this review not fair? (up to 500 characters)', ru: 'Почему отзыв несправедлив? (до 500 символов)', hy: 'Ինչո՞ւ կարծիքն արդար չէ (մինչև 500 նիշ)' },
        send: { en: 'Send for checking', ru: 'Отправить на проверку', hy: 'Ուղարկել ստուգման' },
        cancel: { en: 'Cancel', ru: 'Отмена', hy: 'Չեղարկել' },
        disputesLeft: {
            en: (count) => `Disputes left in these 30 days: ${count}`,
            ru: (count) => `Осталось споров за 30 дней: ${count}`,
            hy: (count) => `30 օրվա մեջ մնացել է վիճարկում՝ ${count}`
        },
        status: {
            OPEN: { en: 'Dispute: being checked', ru: 'Спор: проверяется', hy: 'Վիճարկում․ ստուգվում է' },
            COUNTED: { en: 'Dispute: the review counts', ru: 'Спор: отзыв учитывается', hy: 'Վիճարկում․ կարծիքը հաշվի է առնվում' },
            EXCLUDED: { en: 'Dispute: the review does not count in the check', ru: 'Спор: отзыв не учитывается в проверке', hy: 'Վիճարկում․ կարծիքը ստուգման մեջ հաշվի չի առնվում' }
        },
        failed: { en: 'Could not send. Please try again.', ru: 'Не получилось отправить. Попробуйте ещё раз.', hy: 'Չհաջողվեց ուղարկել։ Փորձեք կրկին։' },
        limit: { en: 'The limit of disputes for this listing is reached.', ru: 'Лимит споров по этому объявлению исчерпан.', hy: 'Այս հայտարարության վիճարկումների սահմանաչափը սպառված է։' },
        already: { en: 'This review cannot be disputed (already disputed or no longer behind a flag).', ru: 'Этот отзыв нельзя оспорить: спор уже был или флаг на нём больше не держится.', hy: 'Այս կարծիքը հնարավոր չէ վիճարկել․ այն արդեն վիճարկվել է կամ այլևս նշման հիմք չէ։' },
        adminMenu: { en: 'Review trust', ru: 'Доверие к отзывам', hy: 'Վստահություն կարծիքներին' },
        adminLead: {
            en: 'Waves and disputes. Decisions change only the weight of a review in the honesty check; the review stays on the page.',
            ru: 'Волны и споры. Решение меняет только вес отзыва в проверке честности, сам отзыв остаётся на странице.',
            hy: 'Ալիքներ և վիճարկումներ։ Որոշումը փոխում է միայն կարծիքի կշիռը ազնվության ստուգման մեջ, կարծիքը մնում է էջում։'
        },
        bursts: { en: 'Unusual waves', ru: 'Необычные волны', hy: 'Անսովոր ալիքներ' },
        newcomers: { en: 'Complaints from new guests', ru: 'Жалобы новых гостей', hy: 'Նոր հյուրերի բողոքներ' },
        newcomersWhy: {
            en: 'There is no warning only because these guests are new. Check their reviews and decide whether they count.',
            ru: 'Предупреждения нет только потому, что эти гости новые. Проверьте их отзывы и решите, учитывать ли их.',
            hy: 'Նախազգուշացում չկա միայն այն պատճառով, որ այս հյուրերը նոր են։ Ստուգեք նրանց կարծիքները և որոշեք՝ հաշվի առնե՞լ դրանք։'
        },
        noNewcomers: { en: 'Nothing to check.', ru: 'Проверять нечего.', hy: 'Ստուգելու բան չկա։' },
        noBursts: { en: 'No open waves.', ru: 'Открытых волн нет.', hy: 'Բաց ալիքներ չկան։' },
        burstLine: {
            en: ({ negative, usual }) => `Bad reviews in the wave: ${negative}, usual for such a period: ${usual}`,
            ru: ({ negative, usual }) => `Негативных отзывов в волне: ${negative}, обычно за такой срок: ${usual}`,
            hy: ({ negative, usual }) => `Բացասական կարծիքներ ալիքում՝ ${negative}, սովորաբար նման ժամանակում՝ ${usual}`
        },
        closeBurst: { en: 'Checked: count these reviews', ru: 'Проверено: учитывать эти отзывы', hy: 'Ստուգված է․ հաշվի առնել այս կարծիքները' },
        disputes: { en: 'Disputes', ru: 'Споры', hy: 'Վիճարկումներ' },
        noDisputes: { en: 'No open disputes.', ru: 'Открытых споров нет.', hy: 'Բաց վիճարկումներ չկան։' },
        hostSays: { en: 'Host', ru: 'Хозяин', hy: 'Տանտեր' },
        showReviews: { en: 'All reviews of the listing', ru: 'Все отзывы объекта', hy: 'Օբյեկտի բոլոր կարծիքները' },
        weight: { en: 'Weight', ru: 'Вес', hy: 'Կշիռ' },
        group: { en: 'Linked reviews', ru: 'Связанных отзывов', hy: 'Կապակցված կարծիքներ' },
        stay: { en: 'Stay', ru: 'Проживание', hy: 'Կացություն' },
        noStay: { en: 'no stay found', ru: 'проживание не найдено', hy: 'կացություն չի գտնվել' },
        paid: { en: 'paid online', ru: 'оплачено онлайн', hy: 'վճարված է առցանց' },
        notPaid: { en: 'no online payment', ru: 'без онлайн-оплаты', hy: 'առանց առցանց վճարման' },
        reason: { en: 'Reason (required)', ru: 'Причина (обязательно)', hy: 'Պատճառ (պարտադիր)' },
        count: { en: 'Count the review', ru: 'Учитывать отзыв', hy: 'Հաշվի առնել կարծիքը' },
        exclude: { en: 'Do not count in the check', ru: 'Не учитывать в проверке', hy: 'Հաշվի չառնել ստուգման մեջ' },
        decided: { en: 'Earlier decision', ru: 'Прошлое решение', hy: 'Նախորդ որոշում' },
        flags: {
            COMPETITOR: { en: 'competitor nearby', ru: 'конкурент рядом', hy: 'մոտակա մրցակից' },
            NEW_ACCOUNT: { en: 'new account', ru: 'новый аккаунт', hy: 'նոր հաշիվ' },
            FIRST_STAY: { en: 'first stay', ru: 'первое проживание', hy: 'առաջին կացություն' },
            SERIAL_NEGATIVE: { en: 'mostly 1-2 stars', ru: 'почти всем ставит 1–2', hy: 'հիմնականում 1–2 աստղ' },
            LINKED_ACCOUNTS: { en: 'linked accounts', ru: 'связанные аккаунты', hy: 'կապակցված հաշիվներ' },
            BURST: { en: 'wave, waiting', ru: 'волна, ждёт проверки', hy: 'ալիք, սպասում է' },
            COUNTED_BY_ADMIN: { en: 'counted by an admin', ru: 'учтён админом', hy: 'հաշվի է առել ադմինը' },
            EXCLUDED_BY_ADMIN: { en: 'excluded by an admin', ru: 'исключён админом', hy: 'բացառել է ադմինը' }
        }
    },
    honesty: {
        title: { en: 'Promises and reviews', ru: 'Обещания и отзывы', hy: 'Խոստումներ և կարծիքներ' },
        index: { en: 'Honesty index', ru: 'Индекс честности', hy: 'Ազնվության ինդեքս' },
        indexHint: {
            en: 'Share of the listing promises that guests confirm (out of those guests wrote about).',
            ru: 'Доля обещаний из описания, которые гости подтверждают (среди тех, о которых гости писали).',
            hy: 'Նկարագրության խոստումների բաժինը, որոնք հյուրերը հաստատում են (նրանցից, որոնց մասին գրել են)։'
        },
        confirmed: { en: 'Confirmed by guests', ru: 'Подтверждено гостями', hy: 'Հաստատված է հյուրերի կողմից' },
        contradicted: { en: 'Guests say otherwise', ru: 'Гости пишут иначе', hy: 'Հյուրերը այլ բան են գրում' },
        hostReply: { en: 'Host reply', ru: 'Ответ хозяина', hy: 'Տանտիրոջ պատասխանը' },
        note: {
            en: 'The listing text is compared with guest reviews automatically; every quote is taken word for word from a review.',
            ru: 'Описание автоматически сравнивается с отзывами гостей; каждая цитата взята из отзыва дословно.',
            hy: 'Նկարագրությունը ավտոմատ համեմատվում է հյուրերի կարծիքների հետ․ յուրաքանչյուր մեջբերում բառացի է։'
        },
        button: { en: 'Listing check', ru: 'Проверка объявления', hy: 'Հայտարարության ստուգում' },
        badgeDraft: {
            en: (days) => `flags · public in ${days} d`,
            ru: (days) => `флаги · публикация через ${days} дн.`,
            hy: (days) => `նշումներ · հրապարակում ${days} օրից`
        },
        badgeFlags: { en: 'guests disagree', ru: 'гости не согласны', hy: 'հյուրերը համաձայն չեն' },
        hostTitle: { en: 'Listing check', ru: 'Проверка объявления', hy: 'Հայտարարության ստուգում' },
        hostLead: {
            en: 'We compare the promises in your description with what guests write. A flag becomes visible to guests only after the grace period; you can fix the description or reply publicly before that.',
            ru: 'Мы сравниваем обещания из вашего описания с тем, что пишут гости. Флаг станет виден гостям только после льготного срока — до этого можно исправить описание или публично ответить.',
            hy: 'Մենք համեմատում ենք ձեր նկարագրության խոստումները հյուրերի գրածի հետ։ Նշումը հյուրերին տեսանելի է դառնում միայն արտոնյալ ժամկետից հետո․ մինչ այդ կարող եք ուղղել նկարագրությունը կամ պատասխանել։'
        },
        empty: {
            en: 'No check yet: it appears after the listing is approved and the AI provider is available.',
            ru: 'Проверки пока нет: она появится после одобрения объявления, если доступен ИИ-провайдер.',
            hy: 'Ստուգում դեռ չկա․ այն կհայտնվի հայտարարության հաստատումից հետո, եթե AI մատակարարը հասանելի է։'
        },
        daysLeft: {
            en: (days) => `Flags become public in ${days} days.`,
            ru: (days) => `Флаги станут видны гостям через ${days} дн.`,
            hy: (days) => `Նշումները հրապարակային կդառնան ${days} օրից։`
        },
        published: { en: 'The report is public.', ru: 'Отчёт опубликован.', hy: 'Հաշվետվությունը հրապարակված է։' },
        colPromise: { en: 'Promise', ru: 'Обещание', hy: 'Խոստում' },
        colStatus: { en: 'Status', ru: 'Статус', hy: 'Կարգավիճակ' },
        colVotes: { en: 'For / against', ru: 'За / против', hy: 'Կողմ / դեմ' },
        status: {
            CONFIRMED: { en: 'Confirmed', ru: 'Подтверждено', hy: 'Հաստատված' },
            CONTRADICTED: { en: 'Guests say otherwise', ru: 'Гости пишут иначе', hy: 'Հյուրերը այլ կերպ են գրում' },
            DISPUTED: { en: 'Disputed', ru: 'Спорно', hy: 'Վիճելի' },
            NO_DATA: { en: 'Not enough reviews', ru: 'Мало отзывов', hy: 'Քիչ կարծիքներ' }
        },
        reportStatus: {
            DRAFT_FOR_HOST: { en: 'Draft for host', ru: 'Черновик для хозяина', hy: 'Սևագիր տանտիրոջ համար' },
            PUBLISHED: { en: 'Published', ru: 'Опубликован', hy: 'Հրապարակված' }
        },
        dismissed: { en: 'dismissed by moderator', ru: 'снято модератором', hy: 'հանված է մոդերատորի կողմից' },
        editDescription: { en: 'Edit description', ru: 'Изменить описание', hy: 'Փոխել նկարագրությունը' },
        reply: { en: 'Reply', ru: 'Ответить', hy: 'Պատասխանել' },
        replyPlaceholder: {
            en: 'A short public reply (up to 300 characters, no links)',
            ru: 'Короткий публичный ответ (до 300 символов, без ссылок)',
            hy: 'Կարճ հրապարակային պատասխան (մինչև 300 նիշ, առանց հղումների)'
        },
        save: { en: 'Save', ru: 'Сохранить', hy: 'Պահպանել' },
        cancel: { en: 'Cancel', ru: 'Отмена', hy: 'Չեղարկել' },
        oftenMention: { en: 'Guests often mention (not in your description)', ru: 'Гости часто упоминают (не из описания)', hy: 'Հյուրերը հաճախ նշում են (նկարագրությունում չկա)' },
        complaintsCount: { en: (n) => `complaints: ${n}`, ru: (n) => `жалоб: ${n}`, hy: (n) => `բողոքներ՝ ${n}` },
        back: { en: 'Back to my listings', ru: 'К моим объявлениям', hy: 'Իմ հայտարարություններին' },
        adminMenu: { en: 'Listing honesty', ru: 'Честность объявлений', hy: 'Հայտարարությունների ազնվություն' },
        adminTitle: { en: 'Listing honesty', ru: 'Честность объявлений', hy: 'Հայտարարությունների ազնվություն' },
        filterAll: { en: 'All', ru: 'Все', hy: 'Բոլորը' },
        adminEmpty: { en: 'No reports yet.', ru: 'Отчётов пока нет.', hy: 'Հաշվետվություններ դեռ չկան։' },
        dismiss: { en: 'Dismiss flag', ru: 'Снять флаг', hy: 'Հանել նշումը' },
        dismissReason: { en: 'Reason (required)', ru: 'Причина (обязательно)', hy: 'Պատճառ (պարտադիր)' },
        removeReply: { en: 'Remove host reply', ru: 'Убрать ответ хозяина', hy: 'Հեռացնել տանտիրոջ պատասխանը' },
        replyInvalid: {
            en: 'The reply must be 1–300 characters of plain text, without links, emails or HTML.',
            ru: 'Ответ — от 1 до 300 символов обычного текста, без ссылок, почты и HTML.',
            hy: 'Պատասխանը պետք է լինի 1–300 նիշ պարզ տեքստ՝ առանց հղումների, էլ. փոստի և HTML-ի։'
        },
        providerDown: {
            en: 'The AI provider is not available right now, so the text could not be checked. Try again later.',
            ru: 'ИИ-провайдер сейчас недоступен, поэтому текст не проверен. Попробуйте позже.',
            hy: 'AI մատակարարը հիմա հասանելի չէ, ուստի տեքստը չստուգվեց։ Փորձեք ավելի ուշ։'
        },
        adminBack: { en: 'Admin panel', ru: 'Админ-панель', hy: 'Ադմինի վահանակ' },
        backfill: { en: 'Recompute all listings', ru: 'Пересчитать все объявления', hy: 'Վերահաշվել բոլորը' },
        backfillState: {
            en: (s) => `Recompute: ${s.state}, ${s.done ?? 0}/${s.listings ?? 0}`,
            ru: (s) => `Пересчёт: ${s.state}, ${s.done ?? 0}/${s.listings ?? 0}`,
            hy: (s) => `Վերահաշվարկ՝ ${s.state}, ${s.done ?? 0}/${s.listings ?? 0}`
        },
        previewTitle: { en: 'Check a text', ru: 'Проверить текст', hy: 'Ստուգել տեքստը' },
        previewDescription: { en: 'Listing description', ru: 'Описание объявления', hy: 'Հայտարարության նկարագրություն' },
        previewReviews: {
            en: 'Reviews, one per line; optional rating first: "2 | Very noisy at night"',
            ru: 'Отзывы, по одному в строке; можно с оценкой: «2 | Ночью очень шумно»',
            hy: 'Կարծիքներ, մեկ տողում մեկը․ կարելի է գնահատականով՝ «2 | Գիշերը շատ աղմկոտ է»'
        },
        previewRun: { en: 'Check', ru: 'Проверить', hy: 'Ստուգել' },
        previewStats: {
            en: (s) => `${s.llmCalls} model calls, ${s.ms} ms, model ${s.model || '—'}`,
            ru: (s) => `${s.llmCalls} вызовов модели, ${s.ms} мс, модель ${s.model || '—'}`,
            hy: (s) => `${s.llmCalls} մոդելի կանչ, ${s.ms} մվ, մոդել ${s.model || '—'}`
        },
        noIndex: { en: 'no index yet', ru: 'индекса пока нет', hy: 'ինդեքս դեռ չկա' }
    },
    reviewSummary: {
        title: { en: 'What guests say', ru: 'Что говорят гости', hy: 'Ինչ են ասում հյուրերը' },
        praised: { en: 'Praised', ru: 'Хвалят', hy: 'Գովում են' },
        complaints: { en: 'Complaints', ru: 'Жалуются', hy: 'Բողոքում են' },
        note: {
            en: (n) => `AI summary of ${n} reviews. Read the reviews below for details.`,
            ru: (n) => `Сводка ИИ по отзывам (${n}). Подробности — в отзывах ниже.`,
            hy: (n) => `AI-ի ամփոփում (${n} կարծիք)։ Մանրամասները՝ ստորև։`
        }
    },
    demand: {
        onTheseDates: {
            en: (city, events) => `On these dates near ${city}: ${events}. Demand is higher than usual, prices may rise.`,
            ru: (city, events) => `На эти даты рядом (${city}): ${events}. Спрос выше обычного — цены могут вырасти.`,
            hy: (city, events) => `Այս օրերին մոտակայքում (${city})՝ ${events}։ Պահանջարկը սովորականից բարձր է, գները կարող են աճել։`
        },
        calmer: { en: 'Dates with lower demand:', ru: 'Даты с меньшим спросом:', hy: 'Ավելի ցածր պահանջարկով օրեր՝' },
        eventPrice: { en: 'Event price', ru: 'Цена на время события', hy: 'Միջոցառման գին' },
        details: { en: 'Details', ru: 'Подробнее', hy: 'Մանրամասն' },
        includes: {
            en: (sum) => `incl. +${sum}`,
            ru: (sum) => `в т. ч. +${sum}`,
            hy: (sum) => `ներառյալ +${sum}`
        },
        whyHigher: {
            en: 'Why some nights cost more',
            ru: 'Почему некоторые ночи дороже',
            hy: 'Ինչու են որոշ գիշերներ ավելի թանկ'
        },
        hostAccepted: {
            en: 'The host accepted these prices because of the event. Other nights cost as usual.',
            ru: 'Хозяин принял эти цены из-за события. Остальные ночи стоят как обычно.',
            hy: 'Տանտերն ընդունել է այս գները միջոցառման պատճառով։ Մնացած գիշերներն ունեն սովորական գին։'
        },
        eventPricedNights: {
            en: (n) => `Event price set by the host on ${n} night(s).`,
            ru: (n) => `Цена на время события, установленная хозяином: ночей — ${n}.`,
            hy: (n) => `Միջոցառման գին՝ սահմանված տանտիրոջ կողմից, գիշերներ՝ ${n}։`
        }
    },
    events: {
        menu: { en: 'Events', ru: 'События', hy: 'Միջոցառումներ' },
        title: { en: 'Events in Armenia', ru: 'События в Армении', hy: 'Միջոցառումներ Հայաստանում' },
        lead: {
            en: 'Guests and hosts only see approved events. Check the date and source before approving.',
            ru: 'Гости и хозяева видят только одобренные события. Перед одобрением проверьте дату и источник.',
            hy: 'Հյուրերը և տանտերերը տեսնում են միայն հաստատված միջոցառումները։ Հաստատելուց առաջ ստուգեք ամսաթիվը և աղբյուրը։'
        },
        all: { en: 'All', ru: 'Все', hy: 'Բոլորը' },
        pending: { en: 'To review', ru: 'На проверке', hy: 'Ստուգման' },
        approved: { en: 'Approved', ru: 'Одобрены', hy: 'Հաստատված' },
        rejected: { en: 'Rejected', ru: 'Отклонены', hy: 'Մերժված' },
        approve: { en: 'Approve', ru: 'Одобрить', hy: 'Հաստատել' },
        reject: { en: 'Reject', ru: 'Отклонить', hy: 'Մերժել' },
        empty: { en: 'No events.', ru: 'Событий нет.', hy: 'Միջոցառումներ չկան։' },
        demo: { en: 'demo', ru: 'демо', hy: 'դեմո' },
        approximate: { en: 'city centre (venue not in catalog)', ru: 'центр города (площадки нет в справочнике)', hy: 'քաղաքի կենտրոն (վայրը ցուցակում չէ)' },
        source: { en: 'Source', ru: 'Источник', hy: 'Աղբյուր' },
        proof: { en: 'Text that confirms the date', ru: 'Фрагмент, подтверждающий дату', hy: 'Ամսաթիվը հաստատող հատված' },
        popularity: { en: 'Popularity', ru: 'Популярность', hy: 'Հանրաճանաչություն' },
        extractTitle: { en: 'Paste an announcement', ru: 'Вставить текст анонса', hy: 'Տեղադրել հայտարարությունը' },
        extractHint: {
            en: 'Paste the text or a page URL. The AI reads the events; nothing is saved until you choose.',
            ru: 'Вставьте текст или ссылку на страницу. ИИ найдёт события; ничего не сохраняется, пока вы не выберете.',
            hy: 'Տեղադրեք տեքստը կամ էջի հղումը։ AI-ն կգտնի միջոցառումները, ոչինչ չի պահվի, մինչև դուք չընտրեք։'
        },
        textPlaceholder: { en: 'Announcement text', ru: 'Текст анонса', hy: 'Հայտարարության տեքստ' },
        extract: { en: 'Extract events', ru: 'Извлечь события', hy: 'Գտնել միջոցառումները' },
        extracting: { en: 'Reading…', ru: 'Читаю…', hy: 'Կարդում եմ…' },
        preview: { en: 'Found in the text', ru: 'Найдено в тексте', hy: 'Գտնված տեքստում' },
        saveSelected: { en: 'Save selected for review', ru: 'Сохранить выбранные на проверку', hy: 'Պահել ընտրվածները ստուգման' },
        aiUnavailable: {
            en: 'The AI is not available now. Add the event by hand.',
            ru: 'ИИ сейчас недоступен. Добавьте событие вручную.',
            hy: 'ԱԲ-ն այժմ հասանելի չէ։ Միջոցառումն ավելացրեք ձեռքով։'
        },
        saved: { en: 'Saved. Approve them in the list below.', ru: 'Сохранено. Одобрите их в списке ниже.', hy: 'Պահված է։ Հաստատեք ստորև ցուցակում։' },
        collect: { en: 'Run collector now (tkt.am)', ru: 'Запустить сборщик (tkt.am)', hy: 'Գործարկել հավաքիչը (tkt.am)' },
        runPricing: { en: 'Recompute host price suggestions', ru: 'Пересчитать рекомендации цен', hy: 'Վերահաշվել գնային առաջարկները' },
        pricingDone: {
            en: (created, updated) => `Price suggestions: ${created} new, ${updated} updated.`,
            ru: (created, updated) => `Рекомендации цен: новых ${created}, обновлено ${updated}.`,
            hy: (created, updated) => `Գնային առաջարկներ՝ նոր ${created}, թարմացված ${updated}։`
        },
        manualTitle: { en: 'Add an event by hand', ru: 'Добавить событие вручную', hy: 'Ավելացնել միջոցառում ձեռքով' },
        manualSave: { en: 'Save for review', ru: 'Сохранить на проверку', hy: 'Պահել ստուգման' },
        fieldTitle: { en: 'Title', ru: 'Название', hy: 'Անվանում' },
        fieldStart: { en: 'Starts', ru: 'Начало', hy: 'Սկիզբ' },
        fieldEnd: { en: 'Ends (optional)', ru: 'Конец (необязательно)', hy: 'Ավարտ (ըստ ցանկության)' },
        fieldCity: { en: 'City or village', ru: 'Город или село', hy: 'Քաղաք կամ գյուղ' },
        cancelEvent: { en: 'Cancel event', ru: 'Отменить событие', hy: 'Չեղարկել միջոցառումը' },
        reschedule: { en: 'Reschedule', ru: 'Перенести', hy: 'Տեղափոխել' },
        impact: {
            en: (total, protectedCount, others) => `Upcoming bookings linked to this event: ${total} (protected: ${protectedCount}, without protection: ${others}).`,
            ru: (total, protectedCount, others) => `Затронет будущих броней: ${total} (с защитой: ${protectedCount}, без защиты: ${others}).`,
            hy: (total, protectedCount, others) => `Կազդի ապագա ամրագրումների վրա՝ ${total} (պաշտպանված՝ ${protectedCount}, առանց պաշտպանության՝ ${others})։`
        },
        newStart: { en: 'New start', ru: 'Новое начало', hy: 'Նոր սկիզբ' },
        newEnd: { en: 'New end', ru: 'Новый конец', hy: 'Նոր ավարտ' },
        reasonRequired: { en: 'Reason (required)', ru: 'Причина (обязательно)', hy: 'Պատճառ (պարտադիր)' },
        confirmCancel: { en: 'Confirm cancellation', ru: 'Подтвердить отмену', hy: 'Հաստատել չեղարկումը' },
        confirmReschedule: { en: 'Confirm new dates', ru: 'Подтвердить новые даты', hy: 'Հաստատել նոր օրերը' },
        back: { en: 'Back', ru: 'Назад', hy: 'Հետ' },
        cancelledNotice: {
            en: 'Event cancelled. Linked bookings are being processed in the background.',
            ru: 'Событие отменено. Связанные брони обрабатываются в фоне.',
            hy: 'Միջոցառումը չեղարկվեց։ Կապված ամրագրումները մշակվում են ֆոնում։'
        },
        rescheduledNotice: {
            en: 'Event moved. Linked bookings are being processed in the background.',
            ru: 'Событие перенесено. Связанные брони обрабатываются в фоне.',
            hy: 'Միջոցառումը տեղափոխվեց։ Կապված ամրագրումները մշակվում են ֆոնում։'
        },
        cancelled: { en: 'Cancelled', ru: 'Отменённые', hy: 'Չեղարկված' },
        rescheduled: { en: 'Rescheduled', ru: 'Перенесённые', hy: 'Տեղափոխված' },
        hintsTitle: { en: 'Missing from the source', ru: 'Пропали у источника', hy: 'Անհետացել են աղբյուրից' },
        hintsLead: {
            en: 'The collector no longer finds these approved events at their source. Nothing was changed: check and decide.',
            ru: 'Сборщик больше не находит эти одобренные события у источника. Ничего не изменено: проверьте и решите сами.',
            hy: 'Հավաքիչն այլևս չի գտնում այս հաստատված միջոցառումները աղբյուրում։ Ոչինչ չի փոխվել․ ստուգեք և որոշեք։'
        },
        missingSince: { en: (date) => `not seen since ${date}`, ru: (date) => `не видно с ${date}`, hy: (date) => `չի երևում ${date}-ից` },
        fieldVenue: { en: 'Venue (optional)', ru: 'Площадка (необязательно)', hy: 'Վայր (ըստ ցանկության)' },
        collected: {
            en: (pages, saved) => `Read ${pages} pages, saved ${saved} events for review.`,
            ru: (pages, saved) => `Прочитано страниц: ${pages}, сохранено событий на проверку: ${saved}.`,
            hy: (pages, saved) => `Կարդացվել է ${pages} էջ, ստուգման է պահվել ${saved} միջոցառում։`
        }
    },
    demoReset: {
        title: { en: 'Demo for the defence', ru: 'Демо для защиты', hy: 'Դեմո պաշտպանության համար' },
        lead: {
            en: 'Brings the demo listings, bookings and events back, with dates from today.',
            ru: 'Возвращает демо-объявления, брони и события в исходный вид, даты считаются от сегодня.',
            hy: 'Վերականգնում է դեմո հայտարարությունները, ամրագրումները և միջոցառումները՝ այսօրվանից հաշվարկված ամսաթվերով։'
        },
        button: { en: 'Prepare the demo', ru: 'Подготовить демо', hy: 'Պատրաստել դեմոն' },
        confirm: {
            en: 'This permanently deletes the demo accounts’ bookings, routes and favorites, and resets the demo listings and events. Data of other accounts is not changed. Test payments are not refunded in Stripe.',
            ru: 'Брони, маршруты и избранное демо-аккаунтов будут удалены без возможности восстановления, демо-объявления и события вернутся в исходный вид. Данные других аккаунтов не изменятся. Тестовые платежи в Stripe не возвращаются.',
            hy: 'Դեմո հաշիվների ամրագրումները, երթուղիները և նախընտրածները կջնջվեն առանց վերականգնման հնարավորության, իսկ դեմո հայտարարություններն ու միջոցառումները կվերադառնան սկզբնական վիճակին։ Մյուս հաշիվների տվյալները չեն փոխվի։ Stripe-ի փորձնական վճարումները չեն վերադարձվում։'
        },
        database: { en: 'Database:', ru: 'База данных:', hy: 'Տվյալների բազա՝' },
        total: {
            en: (count) => `Rows to delete: ${count}`,
            ru: (count) => `Будет удалено строк: ${count}`,
            hy: (count) => `Կջնջվի տող՝ ${count}`
        },
        typeName: {
            en: 'To confirm, type the database name',
            ru: 'Чтобы подтвердить, введите имя базы',
            hy: 'Հաստատելու համար մուտքագրեք բազայի անունը'
        },
        run: { en: 'Delete and prepare', ru: 'Удалить и подготовить', hy: 'Ջնջել և պատրաստել' },
        cancel: { en: 'Cancel', ru: 'Отмена', hy: 'Չեղարկել' },
        row_cases: { en: 'Event protection cases', ru: 'Случаи защиты событием', hy: 'Միջոցառման պաշտպանության դեպքեր' },
        row_signals: { en: 'Booking signals', ru: 'Сигналы броней', hy: 'Ամրագրումների ազդանշաններ' },
        row_routeLegs: { en: 'Route legs', ru: 'Этапы маршрутов', hy: 'Երթուղիների հատվածներ' },
        row_routeSteps: { en: 'Route history steps', ru: 'Шаги истории маршрутов', hy: 'Երթուղիների պատմության քայլեր' },
        row_routes: { en: 'Routes', ru: 'Маршруты', hy: 'Երթուղիներ' },
        row_bookings: { en: 'Bookings', ru: 'Брони', hy: 'Ամրագրումներ' },
        row_favorites: { en: 'Favorites', ru: 'Избранное', hy: 'Նախընտրածներ' },
        row_prices: { en: 'Price suggestions and decisions', ru: 'Рекомендации и решения по ценам', hy: 'Գների առաջարկներ և որոշումներ' },
        row_blocks: { en: 'Closed dates', ru: 'Закрытые даты', hy: 'Փակված ամսաթվեր' },
        row_disputes: { en: 'Review disputes', ru: 'Споры по отзывам', hy: 'Կարծիքների վեճեր' },
        row_decisions: { en: 'Review trust decisions', ru: 'Решения о доверии к отзывам', hy: 'Կարծիքների վստահության որոշումներ' },
        row_bursts: { en: 'Review waves', ru: 'Волны отзывов', hy: 'Կարծիքների ալիքներ' },
        row_overrides: { en: 'Cleared honesty flags', ru: 'Снятые флаги честности', hy: 'Հանված ազնվության դրոշակներ' },
        row_events: { en: 'Demo events', ru: 'Демо-события', hy: 'Դեմո միջոցառումներ' },
        row_reviews: { en: 'Extra reviews by demo guests', ru: 'Лишние отзывы демо-гостей', hy: 'Դեմո հյուրերի ավելորդ կարծիքներ' },
        row_hostReplies: { en: 'Host replies to reviews', ru: 'Ответы хозяина на отзывы', hy: 'Տանտիրոջ պատասխանները կարծիքներին' },
        working: { en: 'Please wait… up to a minute', ru: 'Подождите… до минуты', hy: 'Սպասեք… մինչև մեկ րոպե' },
        failed: { en: 'The demo was not prepared.', ru: 'Подготовить демо не удалось.', hy: 'Դեմոն չհաջողվեց պատրաստել։' },
        allReady: { en: 'Every scene is ready.', ru: 'Все сцены готовы.', hy: 'Բոլոր տեսարանները պատրաստ են։' },
        notReady: { en: 'Some scenes are not ready.', ru: 'Готовы не все сцены.', hy: 'Ոչ բոլոր տեսարաններն են պատրաստ։' },
        ready: { en: 'ready', ru: 'готово', hy: 'պատրաստ է' },
        missing: { en: 'not ready', ru: 'не готово', hy: 'պատրաստ չէ' },
        concert: {
            en: (date) => `Concert date for the AI concierge scene: ${date}`,
            ru: (date) => `Дата концерта для сцены с ИИ-консьержем: ${date}`,
            hy: (date) => `Համերգի ամսաթիվը ԱԲ կոնսիերժի տեսարանի համար՝ ${date}`
        },
        queued: {
            en: (names) => `The model is reading these listings again (1–2 minutes), then the honesty scene is ready: ${names}`,
            ru: (names) => `Модель заново читает объявления (1–2 минуты), после этого сцена с честностью будет готова: ${names}`,
            hy: (names) => `Մոդելը նորից կարդում է հայտարարությունները (1–2 րոպե), դրանից հետո ազնվության տեսարանը պատրաստ կլինի՝ ${names}`
        },
        scene_events: { en: 'Events', ru: 'События', hy: 'Միջոցառումներ' },
        scene_price: { en: 'Accepted event price', ru: 'Принятая цена на событие', hy: 'Միջոցառման ընդունված գին' },
        scene_honesty: { en: 'Listing honesty', ru: 'Честность объявления', hy: 'Հայտարարության ազնվություն' },
        scene_protection: { en: 'Event protection', ru: 'Защита событием', hy: 'Միջոցառման պաշտպանություն' },
        scene_route: { en: 'Route Yerevan → Dilijan → Sevan', ru: 'Маршрут Ереван → Дилижан → Севан', hy: 'Երթուղի Երևան → Դիլիջան → Սևան' },
        scene_amenities: { en: 'Amenities', ru: 'Удобства', hy: 'Հարմարություններ' },
        scene_trip: { en: 'Trip in one message', ru: 'Поездка одним сообщением', hy: 'Ճամփորդություն մեկ հաղորդագրությամբ' },
        scene_concierge: { en: 'AI concierge', ru: 'ИИ-консьерж', hy: 'ԱԲ կոնսիերժ' },
        scene_favorites: { en: 'Favorites', ru: 'Избранное', hy: 'Նախընտրածներ' },
        warn_EVENT_KEPT: {
            en: (detail) => `Event kept because other data depends on it: ${detail}`,
            ru: (detail) => `Событие не изменено, от него зависят другие данные: ${detail}`,
            hy: (detail) => `Միջոցառումը չի փոխվել, դրանից կախված են այլ տվյալներ՝ ${detail}`
        },
        warn_BOOKINGS_KEPT: {
            en: (detail) => `Other accounts’ bookings kept on demo listings: ${detail}`,
            ru: (detail) => `Сохранены брони других аккаунтов в демо-объявлениях: ${detail}`,
            hy: (detail) => `Դեմո հայտարարություններում պահպանվել են այլ հաշիվների ամրագրումները՝ ${detail}`
        },
        warn_TEST_PAYMENTS: {
            en: (detail) => `Test payments not refunded in Stripe: ${detail}`,
            ru: (detail) => `Тестовые платежи, которые остались в Stripe без возврата: ${detail}`,
            hy: (detail) => `Stripe-ում չվերադարձված փորձնական վճարումներ՝ ${detail}`
        },
        warn_HONESTY_BUSY: {
            en: (detail) => `Another honesty check is running. When it finishes, prepare the demo again. Waiting: ${detail}`,
            ru: (detail) => `Уже идёт другая проверка честности. Когда она закончится, подготовьте демо ещё раз. Ждут: ${detail}`,
            hy: (detail) => `Արդեն ընթանում է ազնվության մեկ այլ ստուգում։ Երբ այն ավարտվի, նորից պատրաստեք դեմոն։ Սպասում են՝ ${detail}`
        }
    },
    admin: {
        welcome: {
            en: (name) => `Welcome, ${name}`,
            ru: (name) => `Здравствуйте, ${name}`,
            hy: (name) => `Բարև, ${name}`
        },
        hotels: { en: 'Manage Hotels', ru: 'Отели', hy: 'Հյուրանոցներ' },
        rooms: { en: 'Manage Rooms', ru: 'Номера', hy: 'Սենյակներ' },
        bookings: { en: 'Manage Bookings', ru: 'Брони', hy: 'Ամրագրումներ' },
        moderate: { en: 'Moderate Listings', ru: 'Модерация', hy: 'Մոդերացիա' },
        pendingCount: {
            en: (n) => `${n} waiting for review`,
            ru: (n) => `${n} на проверке`,
            hy: (n) => `${n} սպասում է ստուգման`
        },
        awaitingCount: {
            en: (n) => `${n} awaiting payment`,
            ru: (n) => `${n} ждут оплату`,
            hy: (n) => `${n} սպասում է վճարման`
        },
        confirmedWeek: {
            en: (n) => `${n} confirmed in 7 days`,
            ru: (n) => `${n} подтверждено за 7 дней`,
            hy: (n) => `${n} հաստատված 7 օրում`
        },
        hotelsTitle: { en: 'Hotels', ru: 'Отели', hy: 'Հյուրանոցներ' },
        hotelsLead: {
            en: 'Create the hotel first, then add Standard / Deluxe / Suite rooms to it. Houses stay without a hotel.',
            ru: 'Сначала создайте отель, затем добавьте номера Standard / Deluxe / Suite. Дома — без отеля.',
            hy: 'Նախ ստեղծեք հյուրանոցը, ապա ավելացրեք Standard / Deluxe / Suite սենյակներ։ Տները հյուրանոց չունեն։'
        },
        hotelName: { en: 'Hotel name', ru: 'Название отеля', hy: 'Հյուրանոցի անուն' },
        saveHotel: { en: 'Save hotel', ru: 'Сохранить отель', hy: 'Պահպանել հյուրանոցը' },
        hotelSaved: { en: 'Hotel saved. Now add rooms to it.', ru: 'Отель сохранён. Теперь добавьте номера.', hy: 'Հյուրանոցը պահպանված է։ Այժմ ավելացրեք սենյակներ։' },
        saveFail: { en: 'Could not save hotel', ru: 'Не удалось сохранить отель', hy: 'Չհաջողվեց պահպանել հյուրանոցը' },
        roomCount: {
            en: (n) => `${n} rooms`,
            ru: (n) => `${n} номеров`,
            hy: (n) => `${n} սենյակ`
        },
        allRooms: { en: 'All Rooms', ru: 'Все номера', hy: 'Բոլոր սենյակները' },
        filterType: { en: 'Filter by Room Type:', ru: 'Фильтр по типу номера:', hy: 'Զտել ըստ սենյակի տեսակի՝' },
        allBookings: { en: 'All Bookings', ru: 'Все брони', hy: 'Բոլոր ամրագրումները' },
        filterCode: { en: 'Filter by Booking Number:', ru: 'Фильтр по коду брони:', hy: 'Զտել ըստ ամրագրման համարի՝' },
        enterCode: { en: 'Enter booking number', ru: 'Код брони', hy: 'Ամրագրման կոդ' },
        bookingCode: { en: 'Booking Code:', ru: 'Код брони:', hy: 'Ամրագրման կոդ՝' },
        manageBooking: { en: 'Manage Booking', ru: 'Управлять бронью', hy: 'Կառավարել ամրագրումը' },
        bookingDetail: { en: 'Booking Detail', ru: 'Карточка брони', hy: 'Ամրագրման մանրամասն' },
        booker: { en: 'Guest details', ru: 'Данные гостя', hy: 'Հյուրի տվյալներ' },
        guestEmail: { en: 'Guest Email', ru: 'Email гостя', hy: 'Հյուրի էլ․ հասցե' },
        cancelledOk: { en: 'The booking was successfully cancelled', ru: 'Бронь отменена', hy: 'Ամրագրումը չեղարկված է' },
        moderation: { en: 'Listing moderation', ru: 'Модерация объявлений', hy: 'Հայտարարությունների մոդերացիա' },
        moderationLead: {
            en: 'Approve host listings before they appear in search. Reject needs a reason the host can see.',
            ru: 'Одобряйте объявления хозяев до появления в поиске. При отклонении нужна причина для хозяина.',
            hy: 'Հաստատեք հյուրընկալողի հայտարարությունները որոնումում հայտնվելուց առաջ։ Մերժելիս պետք է պատճառ, որ տերը տեսնի։'
        },
        backAdmin: { en: 'Back to admin', ru: 'К админке', hy: 'Ադմին' },
        emptyFilter: { en: 'No listings in this filter.', ru: 'В этом фильтре нет объявлений.', hy: 'Այս զտիչում հայտարարություն չկա։' },
        pending: { en: 'Pending', ru: 'Ожидают', hy: 'Սպասող' },
        approved: { en: 'Approved', ru: 'Одобренные', hy: 'Հաստատված' },
        rejected: { en: 'Rejected', ru: 'Отклонённые', hy: 'Մերժված' },
        all: { en: 'All', ru: 'Все', hy: 'Բոլորը' },
        approve: { en: 'Approve', ru: 'Одобрить', hy: 'Հաստատել' },
        reject: { en: 'Reject', ru: 'Отклонить', hy: 'Մերժել' },
        confirmReject: { en: 'Confirm reject', ru: 'Подтвердить отклонение', hy: 'Հաստատել մերժումը' },
        open: { en: 'Open', ru: 'Открыть', hy: 'Բացել' },
        reasonHost: { en: 'Reason for the host', ru: 'Причина для хозяина', hy: 'Պատճառ հյուրընկալողի համար' },
        reasonPh: { en: 'Required. The host will see this.', ru: 'Обязательно. Хозяин это увидит.', hy: 'Պարտադիր է։ Հյուրընկալողը կտեսնի։' },
        reason: { en: 'Reason', ru: 'Причина', hy: 'Պատճառ' },
        rejectRequired: { en: 'Rejection reason is required', ru: 'Нужна причина отклонения', hy: 'Մերժման պատճառը պարտադիր է' },
        hostLine: {
            en: (name, email) => `Host: ${name} (${email || 'platform catalog'})`,
            ru: (name, email) => `Хозяин: ${name} (${email || 'каталог платформы'})`,
            hy: (name, email) => `Հյուրընկալող՝ ${name} (${email || 'հարթակի կատալոգ'})`
        },
        catalogHost: { en: 'platform catalog', ru: 'каталог платформы', hy: 'հարթակի կատալոգ' }
    }
};

export const HOUSING_CHIP_OPTIONS = [
    { value: 'all', ...COPY.search.all },
    { value: 'hotels', ...COPY.search.hotels },
    { value: 'homes', ...COPY.search.houses }
];

export const MAP_KIND_CHIP_OPTIONS = [
    { value: '', ...COPY.search.all },
    { value: 'HOTEL', ...COPY.search.hotels },
    { value: 'HOUSE', ...COPY.search.houses }
];

export const SEARCH_KIND_CHIP_OPTIONS = [
    { value: '', ...COPY.search.all },
    { value: 'HOTEL', ...COPY.search.hotels },
    { value: 'HOUSE', ...COPY.search.houses }
];

export function kindLabel(room, locale = 'en') {
    return t(room && String(room.propertyKind).toUpperCase() === 'HOUSE' ? COPY.kind.house : COPY.kind.hotel, locale);
}
