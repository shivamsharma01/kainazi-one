import { ComponentFixture, TestBed } from '@angular/core/testing';
import { StatusBadge } from './status-badge';

describe('StatusBadge', () => {
  let fixture: ComponentFixture<StatusBadge>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [StatusBadge],
    }).compileComponents();
    fixture = TestBed.createComponent(StatusBadge);
  });

  it('maps known statuses to tone classes', () => {
    fixture.componentInstance.value = 'CANCELLED';
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement.querySelector('.status-badge');
    expect(el.className).toContain('danger');
    expect(el.textContent).toContain('CANCELLED');
  });

  it('falls back to neutral for unknown values', () => {
    fixture.componentInstance.value = 'WEIRD_STATE';
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement.querySelector('.status-badge');
    expect(el.className).toContain('neutral');
  });

  it('allows explicit tone override', () => {
    fixture.componentInstance.value = 'NEW';
    fixture.componentInstance.tone = 'warning';
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement.querySelector('.status-badge');
    expect(el.className).toContain('warning');
  });
});
