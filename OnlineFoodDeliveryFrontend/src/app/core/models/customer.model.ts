export interface CustomerProfileResponse {
  customerId: string;
  name: string;
  email: string;
  phone: string;
  address: string;
  role: string;
  active: boolean;
  approved?: boolean;
}

export interface UpdateProfileRequest {
  name: string;
  phone: string;
  address: string;
}
