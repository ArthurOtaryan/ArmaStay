import { render, screen } from '@testing-library/react';
import { ErrorBoundary } from './ErrorBoundary';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

function Broken() {
    throw new Error('boom');
}

describe('ErrorBoundary', () => {
    it('shows a recovery screen instead of a blank app when a page throws', () => {
        const quiet = jest.spyOn(console, 'error').mockImplementation(() => {});
        render(
            <UiLocaleProvider>
                <ErrorBoundary>
                    <Broken />
                </ErrorBoundary>
            </UiLocaleProvider>
        );

        expect(screen.getByRole('alert')).toBeInTheDocument();
        expect(screen.getByText(/something went wrong/i)).toBeInTheDocument();
        quiet.mockRestore();
    });

    it('renders children when nothing fails', () => {
        render(
            <UiLocaleProvider>
                <ErrorBoundary>
                    <p>fine</p>
                </ErrorBoundary>
            </UiLocaleProvider>
        );
        expect(screen.getByText('fine')).toBeInTheDocument();
    });
});
