import { useEffect, useState } from 'react';
import { COMPARE_EVENT, COMPARE_KEY, compareIds } from '../../service/compareList';

/** The comparison list, updated when it changes in this tab or in another one. */
export default function useCompareIds() {
    const [ids, setIds] = useState(compareIds);
    useEffect(() => {
        const refresh = () => setIds(compareIds());
        const onStorage = (event) => {
            if (event.key === COMPARE_KEY) refresh();
        };
        window.addEventListener(COMPARE_EVENT, refresh);
        window.addEventListener('storage', onStorage);
        return () => {
            window.removeEventListener(COMPARE_EVENT, refresh);
            window.removeEventListener('storage', onStorage);
        };
    }, []);
    return ids;
}
