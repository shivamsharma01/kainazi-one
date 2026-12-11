import { channelFormError } from './channel-validation';

describe('channelFormError', () => {
  it('requires a channel type and display name', () => {
    expect(channelFormError({ channelType: '', displayName: 'Main', externalAccountId: '' }, true)).toBe(
      'Choose a channel type',
    );
    expect(channelFormError({ channelType: 'MYNTRA', displayName: '  ', externalAccountId: '' }, true)).toBe(
      'Display name is required',
    );
  });

  it('accepts a complete connection form', () => {
    expect(
      channelFormError({ channelType: 'AMAZON', displayName: 'Amazon Account 1', externalAccountId: 'A1' }, true),
    ).toBeNull();
  });
});
