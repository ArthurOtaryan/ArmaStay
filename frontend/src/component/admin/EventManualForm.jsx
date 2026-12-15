import React, { useState } from 'react';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

const EMPTY = {
    title: '',
    category: 'CONCERT',
    startsOn: '',
    endsOn: '',
    city: '',
    venueName: '',
    popularity: 3,
    audienceScope: 'NATIONAL',
    sourceUrl: ''
};

/**
 * Enter an event by hand (no AI needed, e.g. when the provider is offline). The server resolves the city and
 * the venue coordinates the same way as for extracted events; the event starts as "to review".
 */
const EventManualForm = ({ onSaved, onError }) => {
    const { t } = useUiLocale();
    const [form, setForm] = useState(EMPTY);

    const change = (event) => {
        const { name, value } = event.target;
        setForm((prev) => ({ ...prev, [name]: name === 'popularity' ? Number(value) : value }));
    };

    const submit = async (event) => {
        event.preventDefault();
        try {
            const response = await ApiService.createEvent({ ...form, endsOn: form.endsOn || null, sourceUrl: form.sourceUrl || null });
            if (response.statusCode === 200) {
                setForm(EMPTY);
                onSaved(response.event);
            } else {
                onError(response.message);
            }
        } catch (saveError) {
            onError(saveError.response?.data?.message || saveError.message);
        }
    };

    return (
        <details className="events-manual">
            <summary>{t(COPY.events.manualTitle)}</summary>
            <form onSubmit={submit}>
                <input name="title" value={form.title} onChange={change} placeholder={t(COPY.events.fieldTitle)} required />
                <select name="category" value={form.category} onChange={change} aria-label="category">
                    {['CONCERT', 'FESTIVAL', 'SPORT', 'CONFERENCE', 'HOLIDAY', 'OTHER'].map((value) => <option key={value}>{value}</option>)}
                </select>
                <label>{t(COPY.events.fieldStart)} <input type="date" name="startsOn" value={form.startsOn} onChange={change} required /></label>
                <label>{t(COPY.events.fieldEnd)} <input type="date" name="endsOn" value={form.endsOn} onChange={change} /></label>
                <input name="city" value={form.city} onChange={change} placeholder={t(COPY.events.fieldCity)} required />
                <input name="venueName" value={form.venueName} onChange={change} placeholder={t(COPY.events.fieldVenue)} />
                <label>{t(COPY.events.popularity)}{' '}
                    <select name="popularity" value={form.popularity} onChange={change}>
                        {[1, 2, 3, 4, 5].map((value) => <option key={value} value={value}>{value}</option>)}
                    </select>
                </label>
                <select name="audienceScope" value={form.audienceScope} onChange={change} aria-label="audience">
                    {['LOCAL', 'NATIONAL', 'DIASPORA', 'INTERNATIONAL'].map((value) => <option key={value}>{value}</option>)}
                </select>
                <input type="url" name="sourceUrl" value={form.sourceUrl} onChange={change} placeholder={t(COPY.events.source) + ' (https://…)'} />
                <button type="submit" className="hotel-action-button">{t(COPY.events.manualSave)}</button>
            </form>
        </details>
    );
};

export default EventManualForm;
