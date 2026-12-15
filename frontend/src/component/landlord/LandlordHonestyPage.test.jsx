import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import LandlordHonestyPage from './LandlordHonestyPage';
import ApiService from '../../service/ApiService';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

jest.mock('../../service/ApiService', () => ({
    __esModule: true,
    default: {
        getLandlordHonesty: jest.fn(),
        getReviewDisputes: jest.fn(),
        replyToHonestyFlag: jest.fn()
    }
}));

const report = {
    roomId: 9,
    status: 'DRAFT_FOR_HOST',
    honestyIndex: 50,
    daysUntilPublic: 12,
    hasFlags: true,
    claims: [
        { aspect: 'NOISE', aspectLabel: 'Noise', claim: 'quiet street', sourceQuote: 'quiet street', status: 'CONTRADICTED',
            supporting: 1, contradicting: 3, quotes: ['bar under the windows'], dismissed: false, hostReply: null },
        { aspect: 'WIFI', aspectLabel: 'Wi-Fi', claim: 'fast Wi-Fi', sourceQuote: 'fast Wi-Fi', status: 'CONFIRMED',
            supporting: 4, contradicting: 0, quotes: [], dismissed: false, hostReply: null }
    ],
    guestsOftenMention: [{ aspect: 'PARKING', aspectLabel: 'Parking', complaints: 3, example: 'no parking nearby' }]
};

const renderPage = () => render(
    <UiLocaleProvider>
        <MemoryRouter initialEntries={['/landlord/listings/9/honesty']}>
            <Routes>
                <Route path="/landlord/listings/:roomId/honesty" element={<LandlordHonestyPage />} />
                <Route path="/landlord/listings/:roomId" element={<p>edit form</p>} />
            </Routes>
        </MemoryRouter>
    </UiLocaleProvider>
);

describe('host listing check page', () => {
    beforeEach(() => jest.clearAllMocks());

    test('shows promises with statuses, days before publication and unpromised complaints', async () => {
        ApiService.getLandlordHonesty.mockResolvedValue({ data: report });
        renderPage();

        expect(await screen.findByText('Flags become public in 12 days.')).toBeInTheDocument();
        expect(ApiService.getLandlordHonesty).toHaveBeenCalledWith('9', 'en');
        expect(screen.getByText('Guests say otherwise')).toBeInTheDocument();
        expect(screen.getByText('Confirmed')).toBeInTheDocument();
        expect(screen.getByText('«bar under the windows»')).toBeInTheDocument();
        expect(screen.getByText('1 / 3')).toBeInTheDocument();
        expect(screen.getByText(/complaints: 3/)).toBeInTheDocument();
        expect(screen.getAllByRole('button', { name: 'Reply' })).toHaveLength(1);
    });

    test('a promise that comes from a ticked amenity says so (AMN-6)', async () => {
        ApiService.getLandlordHonesty.mockResolvedValue({ data: { ...report, claims: [
            { aspect: 'HEATING_COOLING', aspectLabel: 'Heating / air conditioning', claim: 'Ticked amenity: Air conditioning',
                sourceQuote: 'Air conditioning', source: 'AMENITY', status: 'CONTRADICTED', supporting: 1, contradicting: 3,
                quotes: ['no AC, 32 degrees at night'], dismissed: false, hostReply: null }
        ] } });
        renderPage();

        expect(await screen.findByText(/ticked in amenities/)).toBeInTheDocument();
        expect(screen.getByText('«no AC, 32 degrees at night»')).toBeInTheDocument();
    });

    test('the host replies to a flag and the report reloads', async () => {
        ApiService.getLandlordHonesty.mockResolvedValueOnce({ data: report }).mockResolvedValueOnce({
            data: { ...report, claims: [{ ...report.claims[0], hostReply: 'New windows since May' }, report.claims[1]] }
        });
        ApiService.replyToHonestyFlag.mockResolvedValue({ statusCode: 200 });
        renderPage();

        fireEvent.click(await screen.findByRole('button', { name: 'Reply' }));
        fireEvent.change(screen.getByRole('textbox'), { target: { value: 'New windows since May' } });
        fireEvent.click(screen.getByRole('button', { name: 'Save' }));

        await waitFor(() => expect(ApiService.replyToHonestyFlag).toHaveBeenCalledWith('9', 'NOISE', 'New windows since May'));
        expect(await screen.findByText('New windows since May')).toBeInTheDocument();
    });

    test('a rejected reply explains the rule in the interface language', async () => {
        ApiService.getLandlordHonesty.mockResolvedValue({ data: report });
        ApiService.replyToHonestyFlag.mockRejectedValue({ response: { status: 400, data: { message: 'Reply must be 1-300 characters' } } });
        renderPage();

        fireEvent.click(await screen.findByRole('button', { name: 'Reply' }));
        fireEvent.change(screen.getByRole('textbox'), { target: { value: 'See https://example.com' } });
        fireEvent.click(screen.getByRole('button', { name: 'Save' }));

        expect(await screen.findByText(/without links, emails or HTML/)).toBeInTheDocument();
    });

    test('empty state, and the edit button opens the listing form', async () => {
        ApiService.getLandlordHonesty.mockResolvedValueOnce({ data: null });
        renderPage();
        expect(await screen.findByText(/No check yet/)).toBeInTheDocument();
    });

    test('edit description button goes to the listing form', async () => {
        ApiService.getLandlordHonesty.mockResolvedValue({ data: report });
        renderPage();
        fireEvent.click(await screen.findByRole('button', { name: 'Edit description' }));
        expect(await screen.findByText('edit form')).toBeInTheDocument();
    });
});
