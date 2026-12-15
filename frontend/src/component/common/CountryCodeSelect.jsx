import React from 'react';

const COUNTRY_CODES = [
        { code: '+374', country: 'Armenia', maxLength: 8 },
        { code: '+7', country: 'Russia', maxLength: 10 },
        { code: '+1', country: 'United States', maxLength: 10 },
        { code: '+44', country: 'United Kingdom', maxLength: 10 },
        { code: '+49', country: 'Germany', maxLength: 11 },
        { code: '+33', country: 'France', maxLength: 9 },
        { code: '+39', country: 'Italy', maxLength: 10 },
        { code: '+34', country: 'Spain', maxLength: 9 },
        { code: '+86', country: 'China', maxLength: 11 },
        { code: '+81', country: 'Japan', maxLength: 10 },
        { code: '+82', country: 'South Korea', maxLength: 10 },
        { code: '+91', country: 'India', maxLength: 10 },
        { code: '+55', country: 'Brazil', maxLength: 11 },
        { code: '+52', country: 'Mexico', maxLength: 10 },
        { code: '+61', country: 'Australia', maxLength: 9 },
        { code: '+64', country: 'New Zealand', maxLength: 9 },
        { code: '+27', country: 'South Africa', maxLength: 9 },
        { code: '+20', country: 'Egypt', maxLength: 10 },
        { code: '+971', country: 'UAE', maxLength: 9 },
        { code: '+966', country: 'Saudi Arabia', maxLength: 9 },
        { code: '+995', country: 'Georgia', maxLength: 9 },
        { code: '+996', country: 'Kyrgyzstan', maxLength: 9 },
        { code: '+998', country: 'Uzbekistan', maxLength: 9 },
        { code: '+992', country: 'Tajikistan', maxLength: 9 },
        { code: '+993', country: 'Turkmenistan', maxLength: 8 },
        { code: '+98', country: 'Iran', maxLength: 10 },
        { code: '+31', country: 'Netherlands', maxLength: 9 },
        { code: '+32', country: 'Belgium', maxLength: 9 },
        { code: '+41', country: 'Switzerland', maxLength: 9 },
        { code: '+43', country: 'Austria', maxLength: 10 },
        { code: '+46', country: 'Sweden', maxLength: 9 },
        { code: '+47', country: 'Norway', maxLength: 8 },
        { code: '+45', country: 'Denmark', maxLength: 8 },
        { code: '+358', country: 'Finland', maxLength: 9 },
        { code: '+48', country: 'Poland', maxLength: 9 },
        { code: '+420', country: 'Czech Republic', maxLength: 9 },
        { code: '+36', country: 'Hungary', maxLength: 9 },
        { code: '+30', country: 'Greece', maxLength: 10 },
        { code: '+351', country: 'Portugal', maxLength: 9 },
        { code: '+353', country: 'Ireland', maxLength: 9 },
        { code: '+380', country: 'Ukraine', maxLength: 9 },
        { code: '+40', country: 'Romania', maxLength: 9 },
        { code: '+359', country: 'Bulgaria', maxLength: 9 },
        { code: '+385', country: 'Croatia', maxLength: 9 },
        { code: '+381', country: 'Serbia', maxLength: 9 },
        { code: '+421', country: 'Slovakia', maxLength: 9 },
        { code: '+386', country: 'Slovenia', maxLength: 8 },
        { code: '+355', country: 'Albania', maxLength: 9 },
        { code: '+370', country: 'Lithuania', maxLength: 8 },
        { code: '+371', country: 'Latvia', maxLength: 8 }
];

export function phoneMaxLength(code) {
    const match = COUNTRY_CODES.find((country) => country.code === code);
    return match ? match.maxLength : null;
}

const CountryCodeSelect = ({ value, onChange, className }) => {
    const countryCodes = [...COUNTRY_CODES].sort((a, b) => a.country.localeCompare(b.country));

    return (
        <select 
            value={value} 
            onChange={onChange}
            className={className}
        >
            <option value="" disabled selected>Select Country</option>
            {countryCodes.map(({ code, country }) => (
                <option key={code} value={code}>
                    {country} ({code})
                </option>
            ))}
        </select>
    );
};

export default CountryCodeSelect; 