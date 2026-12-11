export interface CurrentUser {
  userId: string;
  email: string;
  displayName: string;
  role: 'OWNER' | 'MEMBER' | string;
  tenantId: string;
  tenantName: string;
  tenantSlug: string;
}

export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: CurrentUser;
}

export interface MemberResponse {
  userId: string;
  email: string;
  displayName: string;
  role: string;
  tenantId: string;
}
