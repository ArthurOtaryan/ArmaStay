import { citiesInMarz, stayGeoLine, stayTagCaption } from './stayGeo';
import { labelCity, labeledCities } from './geoLabels';

describe('Armenia stay geo labels', () => {
    test('captions follow the UI locale', () => {
        expect(stayTagCaption('LAKE')).toBe('Lake');
        expect(stayTagCaption('LAKE', 'ru')).toBe('Озеро');
        expect(stayTagCaption('LAKE', 'hy')).toBe('Լիճ');
        expect(stayTagCaption('SKI', 'ru')).toBe('Горные лыжи');
        expect(stayTagCaption('SKI', 'hy')).toBe('Դահուկային');
    });

    test('card line joins city, marz and tags in the selected language', () => {
        expect(stayGeoLine({ marz: 'Gegharkunik', stayTags: ['LAKE'] }))
            .toBe('Gegharkunik · Lake');
        expect(stayGeoLine({ city: 'Sevan', marz: 'Gegharkunik', stayTags: ['LAKE'] }, 'ru'))
            .toBe('Севан · Гегаркуник · Озеро');
        expect(stayGeoLine({ city: 'Tsaghkadzor', marz: 'Kotayk', stayTags: ['SKI'] }, 'hy'))
            .toBe('Ծաղկաձոր · Կոտայք · Դահուկային');
    });

    test('Yerevan city and marz are not duplicated', () => {
        expect(stayGeoLine({ city: 'Yerevan', marz: 'Yerevan', stayTags: ['CITY'] }, 'hy'))
            .toBe('Երևան · Քաղաք');
    });
});

describe('cities in a marz', () => {
    const catalog = [
        { name: 'Yerevan', marz: 'Yerevan' },
        { name: 'Sevan', marz: 'Gegharkunik' },
        { name: 'Gyumri', marz: 'Shirak' },
        { name: 'Tsaghkadzor', marz: 'Kotayk' },
        { name: 'Hrazdan', marz: 'Kotayk' }
    ];
    const cities = ['Yerevan', 'Sevan', 'Gyumri', 'Tsaghkadzor', 'Hrazdan'];

    test('no marz keeps every city', () => {
        expect(citiesInMarz(cities, catalog, '')).toEqual(cities);
    });

    test('Gegharkunik keeps only Sevan', () => {
        expect(citiesInMarz(cities, catalog, 'Gegharkunik')).toEqual(['Sevan']);
    });

    test('Kotayk keeps its own cities and drops Yerevan and Gyumri', () => {
        expect(citiesInMarz(cities, catalog, 'Kotayk')).toEqual(['Tsaghkadzor', 'Hrazdan']);
    });

    test('an empty catalog does not hide cities before it loads', () => {
        expect(citiesInMarz(cities, [], 'Gegharkunik')).toEqual(cities);
    });
});

describe('city display labels', () => {
    test('dropdown values stay English while labels follow locale', () => {
        const cities = labeledCities(['Yerevan', 'Sevan', 'Dilijan'], 'hy');
        expect(cities).toEqual(expect.arrayContaining([
            { value: 'Yerevan', label: 'Երևան' },
            { value: 'Sevan', label: 'Սևան' },
            { value: 'Dilijan', label: 'Դիլիջան' }
        ]));
        expect(cities).toHaveLength(3);
        expect(labelCity('Yerevan', 'ru')).toBe('Ереван');
        expect(labelCity('UnknownTown', 'hy')).toBe('UnknownTown');
    });
});
