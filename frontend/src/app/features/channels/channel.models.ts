export type ChannelType = 'MYNTRA' | 'AMAZON' | 'FLIPKART';
export type ChannelStatus = 'PENDING' | 'ACTIVE' | 'INACTIVE' | 'ERROR';

export interface ChannelConnection {
  id: string;
  tenantId: string;
  channelType: ChannelType;
  displayName: string;
  externalAccountId: string | null;
  status: ChannelStatus;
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
