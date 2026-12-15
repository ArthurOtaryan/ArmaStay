import { fireEvent, render, screen, within } from '@testing-library/react';
import RoomPhotoMosaic from './RoomPhotoMosaic';
import { UiLocaleProvider } from '../../context/UiLocaleContext';

const photos = ['a.jpg', 'b.jpg', 'c.jpg', 'd.jpg', 'e.jpg', 'f.jpg', 'g.jpg'];

const renderIt = (list = photos) => render(
    <UiLocaleProvider>
        <RoomPhotoMosaic photos={list} title="Demo flat" />
    </UiLocaleProvider>
);

describe('room photo mosaic', () => {
    test('shows at most five tiles and offers all photos', () => {
        const { container } = renderIt();
        expect(container.querySelector('.rd-mosaic-5')).toBeInTheDocument();
        expect(container.querySelectorAll('.rd-mosaic-tile')).toHaveLength(5);
        expect(screen.getByRole('button', { name: /7/ })).toBeInTheDocument();
    });

    test('opens the viewer, steps with the arrow key and closes with Escape', () => {
        renderIt();
        fireEvent.click(screen.getAllByRole('button', { name: /1$/ })[0]);
        expect(screen.getByRole('dialog')).toBeInTheDocument();
        expect(within(screen.getByRole('dialog')).getByText('1 / 7')).toBeInTheDocument();
        expect(document.body.classList.contains('nav-open')).toBe(true);

        fireEvent.keyDown(document, { key: 'ArrowRight' });
        expect(within(screen.getByRole('dialog')).getByText('2 / 7')).toBeInTheDocument();
        fireEvent.keyDown(document, { key: 'ArrowLeft' });
        fireEvent.keyDown(document, { key: 'ArrowLeft' });
        expect(within(screen.getByRole('dialog')).getByText('7 / 7')).toBeInTheDocument();

        fireEvent.keyDown(document, { key: 'Escape' });
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(document.body.classList.contains('nav-open')).toBe(false);
    });

    test('one photo: a single tile and no "all photos" button', () => {
        const { container } = renderIt(['only.jpg']);
        expect(container.querySelector('.rd-mosaic-1')).toBeInTheDocument();
        expect(container.querySelector('.rd-mosaic-all')).not.toBeInTheDocument();
    });

    test('no photos: nothing rendered', () => {
        const { container } = renderIt([]);
        expect(container).toBeEmptyDOMElement();
    });
});
