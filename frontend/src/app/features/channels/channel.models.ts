export type ChannelType = 'MYNTRA' | 'AMAZON' | 'FLIPKART' | 'MOCK';
export type ChannelStatus = 'PENDING' | 'ACTIVE' | 'INACTIVE' | 'ERROR';
export type ChannelAuthType = 'NONE' | 'API_KEY' | 'TOKEN' | 'OAUTH2' | 'BASIC';
export type ChannelAuthStatus = 'NOT_CONFIGURED' | 'CONFIGURED' | 'EXPIRED' | 'INVALID' | 'HEALTHY';
export type ChannelSyncHealth = 'UNKNOWN' | 'HEALTHY' | 'DEGRADED' | 'FAILING';

export interface ChannelConnection {
  id: string;
  tenantId: string;
  channelType: ChannelType;
  displayName: string;
  externalAccountId: string | null;
  status: ChannelStatus;
  authType: ChannelAuthType;
  authStatus: ChannelAuthStatus;
  credentialsConfigured: boolean;
  tokenExpiresAt: string | null;
  lastAuthAt: string | null;
  lastSyncAt: string | null;
  syncHealth: ChannelSyncHealth;
  integrationVersion: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ChannelPage {
  items: ChannelConnection[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface ChannelFormValue {
  channelType: ChannelType | '';
  displayName: string;
  externalAccountId: string;
}
