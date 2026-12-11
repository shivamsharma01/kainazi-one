import { ChannelFormValue } from './channel.models';

export function channelFormError(value: ChannelFormValue, requireType: boolean): string | null {
  if (requireType && !value.channelType) {
    return 'Choose a channel type';
  }
  if (!value.displayName.trim()) {
    return 'Display name is required';
  }
  if (value.displayName.trim().length > 120) {
    return 'Display name must be 120 characters or fewer';
  }
  if (value.externalAccountId.trim().length > 120) {
    return 'External account id must be 120 characters or fewer';
  }
  return null;
}
