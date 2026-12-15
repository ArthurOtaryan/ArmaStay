import React, { useEffect, useState } from 'react';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

/** "Prepare the demo" (PRD-5). Only a dev server has the endpoint, so elsewhere nothing is shown. */
const DemoResetPanel = () => {
    const { t } = useUiLocale();
    const [available, setAvailable] = useState(false);
    const [busy, setBusy] = useState(false);
    const [preview, setPreview] = useState(null);
    const [typed, setTyped] = useState('');
    const [result, setResult] = useState(null);
    const [error, setError] = useState('');

    useEffect(() => {
        let cancelled = false;
        Promise.resolve(ApiService.getDemoResetAvailable())
            .then((found) => !cancelled && setAvailable(found === true))
            .catch(() => {});
        return () => {
            cancelled = true;
        };
    }, []);

    const closePreview = () => {
        setPreview(null);
        setTyped('');
    };

    const run = async (request, done) => {
        setBusy(true);
        setError('');
        setResult(null);
        try {
            done((await request()).data);
        } catch (requestError) {
            setError(requestError.response?.data?.message || requestError.message);
        } finally {
            setBusy(false);
        }
    };

    const showPreview = () => {
        closePreview();
        run(() => ApiService.getDemoResetPreview(), setPreview);
    };

    const reset = (event) => {
        event.preventDefault();
        if (busy || !preview || typed !== preview.database) {
            return;
        }
        closePreview();
        run(() => ApiService.resetDemo(typed), setResult);
    };

    if (!available) {
        return null;
    }
    const scenes = result?.scenes || [];
    const queued = result?.modelQueued || [];
    return (
        <section className="demo-reset" aria-labelledby="demo-reset-title">
            <h2 id="demo-reset-title">{t(COPY.demoReset.title)}</h2>
            <p>{t(COPY.demoReset.lead)}</p>
            {!preview && (
                <button type="button" onClick={showPreview} disabled={busy} aria-busy={busy}>
                    {t(busy ? COPY.demoReset.working : COPY.demoReset.button)}
                </button>
            )}
            {preview && (
                <form onSubmit={reset} aria-labelledby="demo-reset-title">
                    <p>{t(COPY.demoReset.database)} <strong>{preview.database}</strong></p>
                    <p>{t(COPY.demoReset.total, preview.total)}</p>
                    <ul>
                        {Object.entries(preview.rows || {}).filter(([, count]) => count > 0).map(([kind, count]) => (
                            <li key={kind}>{t(COPY.demoReset[`row_${kind}`])}: {count}</li>
                        ))}
                    </ul>
                    {preview.testPayments > 0 && <p>⚠️ {t(COPY.demoReset.warn_TEST_PAYMENTS, preview.testPayments)}</p>}
                    <p>{t(COPY.demoReset.confirm)}</p>
                    <label htmlFor="demo-reset-database">{t(COPY.demoReset.typeName)}</label>
                    <input id="demo-reset-database" type="text" value={typed} autoComplete="off" spellCheck={false}
                        autoCapitalize="none" onChange={(event) => setTyped(event.target.value)} />
                    <div className="demo-reset-actions">
                        <button type="submit" disabled={typed !== preview.database}>{t(COPY.demoReset.run)}</button>
                        <button type="button" onClick={closePreview}>{t(COPY.demoReset.cancel)}</button>
                    </div>
                </form>
            )}
            {error && <p className="error-message" role="alert">{t(COPY.demoReset.failed)} {error}</p>}
            {result && (
                <div role="status">
                    <p><strong>{t(scenes.every((scene) => scene.ready) ? COPY.demoReset.allReady : COPY.demoReset.notReady)}</strong></p>
                    <ul>
                        {scenes.map((scene) => (
                            <li key={scene.id}>
                                {scene.ready ? '✅' : '⚠️'} {t(COPY.demoReset[`scene_${scene.id}`])}: {t(scene.ready ? COPY.demoReset.ready : COPY.demoReset.missing)}
                            </li>
                        ))}
                    </ul>
                    {result.concertDate && <p>{t(COPY.demoReset.concert, result.concertDate)}</p>}
                    {queued.length > 0 && <p>{t(COPY.demoReset.queued, queued.join(', '))}</p>}
                    {(result.warnings || []).map((warning) => (
                        <p key={`${warning.code}-${warning.detail}`}>⚠️ {t(COPY.demoReset[`warn_${warning.code}`], warning.detail)}</p>
                    ))}
                </div>
            )}
        </section>
    );
};

export default DemoResetPanel;
