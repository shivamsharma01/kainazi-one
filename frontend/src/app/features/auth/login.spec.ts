import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { LoginPage } from './login';

describe('LoginPage', () => {
  it('shows client validation before calling the API', async () => {
    const login = vi.fn();
    await TestBed.configureTestingModule({
      imports: [LoginPage],
      providers: [provideRouter([]), { provide: AuthService, useValue: { login } }],
    }).compileComponents();

    const fixture = TestBed.createComponent(LoginPage);
    const page = fixture.componentInstance;
    page.email = '';
    page.password = '';
    await page.submit();
    fixture.detectChanges();

    expect(page.error()).toBe('Email is required');
    expect(login).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Email is required');
  });
});
