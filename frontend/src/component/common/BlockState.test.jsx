import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { BlockBoundary, BlockError, BlockSkeleton, useBlockData } from './BlockState';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

const show = (node) => render(<UiLocaleProvider>{node}</UiLocaleProvider>);

const Block = ({ request }) => {
    const { data, state, retry } = useBlockData(request);
    if (state === 'loading') {
        return <BlockSkeleton />;
    }
    if (state === 'failed') {
        return <BlockError title="failed" onRetry={retry} />;
    }
    return <p>{data || 'empty'}</p>;
};

function Broken() {
    throw new Error('boom');
}

describe('one block', () => {
    test('a crash leaves the rest of the page, and a new key tries again', () => {
        const quiet = jest.spyOn(console, 'error').mockImplementation(() => {});
        const page = (key, child) => (
            <UiLocaleProvider><h1>listing</h1><BlockBoundary resetKey={key}>{child}</BlockBoundary></UiLocaleProvider>
        );
        const { rerender } = render(page(1, <Broken />));
        expect(screen.getByRole('heading', { name: 'listing' })).toBeInTheDocument();
        expect(screen.getByRole('alert')).toHaveTextContent(/this part of the page/i);
        rerender(page(2, <p>works</p>));
        expect(screen.getByText('works')).toBeInTheDocument();
        quiet.mockRestore();
    });

    test('loading, failed, retry, ready', async () => {
        const request = jest.fn().mockRejectedValueOnce(new Error('down')).mockResolvedValueOnce({ data: 'loaded' });
        show(<Block request={request} />);
        expect(screen.getByRole('status')).toBeInTheDocument();
        userEvent.click(await screen.findByRole('button', { name: 'Retry' }));
        expect(await screen.findByText('loaded')).toBeInTheDocument();
        expect(request).toHaveBeenCalledTimes(2);
    });

    test('404 and an empty answer are "no data", not an error', async () => {
        show(<Block request={() => null} />);
        expect(await screen.findByText('empty')).toBeInTheDocument();
        const off = jest.fn().mockRejectedValue({ response: { status: 404 } });
        show(<Block request={off} />);
        await waitFor(() => expect(screen.getAllByText('empty')).toHaveLength(2));
    });

    test('a late answer for the previous listing is ignored', async () => {
        let answerFirst;
        const first = jest.fn(() => new Promise((resolve) => { answerFirst = resolve; }));
        const second = jest.fn().mockResolvedValue({ data: 'second' });
        const { rerender } = show(<Block request={first} />);
        rerender(<UiLocaleProvider><Block request={second} /></UiLocaleProvider>);
        expect(await screen.findByText('second')).toBeInTheDocument();
        answerFirst({ data: 'first' });
        await waitFor(() => expect(screen.queryByText('first')).not.toBeInTheDocument());
        expect(screen.getByText('second')).toBeInTheDocument();
    });
});
