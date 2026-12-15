export function formatPersonName(user) {
    if (!user) {
        return '';
    }
    return [user.firstName, user.lastName].filter(Boolean).join(' ').trim();
}
