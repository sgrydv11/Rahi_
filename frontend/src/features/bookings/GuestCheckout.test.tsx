import {renderToString} from 'react-dom/server';
import {MemoryRouter} from 'react-router';
import {expect,it} from 'vitest';
import {GuestCheckout} from './GuestCheckout';
it('offers inline email verification and explicit consent without asking for a password',()=>{
 const html=renderToString(<MemoryRouter><GuestCheckout/></MemoryRouter>);
 expect(html).toContain('Book as a guest');expect(html).toContain('Guest email');
 expect(html).toContain('type="email"');expect(html).not.toContain('type="password"');
 expect(html.match(/type="checkbox"/g)).toHaveLength(2);
 expect(html).toContain('passenger account is created automatically');
 expect(html).toContain('direct payment to the driver');
});
