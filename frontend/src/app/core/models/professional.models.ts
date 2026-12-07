export type VerificationStatus = 'PENDING' | 'VERIFIED' | 'REJECTED';
export type PriceType = 'FIXED' | 'INDICATIVE' | 'STARTING_FROM' | 'PER_GUEST' | 'ON_QUOTE';
export type AvailabilityStatus = 'BLOCKED_MANUAL' | 'BOOKED';
export type ModerationStatus = 'PUBLISHED' | 'FLAGGED' | 'HIDDEN';

export interface ReviewItem {
  id: number;
  bookingId: number;
  professionalId: number;
  professionalName: string;
  organizerName: string;
  rating: number;
  comment?: string | null;
  moderationStatus: ModerationStatus;
  moderationReason?: string | null;
  createdAt: string;
}

export interface ServiceImage {
  id: number;
  imageUrl: string;
  displayOrder: number;
  isCover: boolean;
}

export interface ServiceOffering {
  id: number;
  categoryId: number;
  categoryName: string;
  title: string;
  description?: string | null;
  priceType: PriceType;
  minPrice?: number | null;
  maxPrice?: number | null;
  priceUpdatedAt: string;
  active: boolean;
  isDemo: boolean;
  images: ServiceImage[];
}

export interface ProfessionalArea {
  cityId: number;
  cityName: string;
  travelFee?: number | null;
  note?: string | null;
}

export interface Availability {
  id: number;
  unavailableDate: string;
  status: AvailabilityStatus;
  note?: string | null;
}

export interface ProfessionalCard {
  id: number;
  businessName: string;
  description?: string | null;
  primaryCityId: number;
  primaryCityName: string;
  verificationStatus: VerificationStatus;
  averageRating: number;
  reviewCount: number;
  isDemo: boolean;
  startingPrice?: number | null;
  coverImageUrl?: string | null;
  secondaryImageUrl?: string | null;
  categories: string[];
  interventionCities: string[];
}

export interface ProfessionalDetail {
  id: number;
  businessName: string;
  description?: string | null;
  primaryCityId: number;
  primaryCityName: string;
  address?: string | null;
  websiteUrl?: string | null;
  instagramHandle?: string | null;
  phone?: string | null;
  verificationStatus: VerificationStatus;
  averageRating: number;
  reviewCount: number;
  isDemo: boolean;
  areas: ProfessionalArea[];
  services: ServiceOffering[];
  upcomingUnavailableDates: Availability[];
  reviews: ReviewItem[];
}

export interface ProfessionalProfilePayload {
  businessName: string;
  description?: string;
  primaryCityId: number;
  address?: string;
  websiteUrl?: string;
  instagramHandle?: string;
  areas: { cityId: number; travelFee?: number | null; note?: string }[];
}

export interface ServiceOfferingPayload {
  categoryId: number;
  title: string;
  description?: string;
  priceType: PriceType;
  minPrice?: number | null;
  maxPrice?: number | null;
  active?: boolean;
}

export interface SearchFilters {
  cityId?: number | null;
  categoryId?: number | null;
  maxBudget?: number | null;
  eventDate?: string | null;
  minRating?: number | null;
  query?: string | null;
  sortBy?: 'score' | 'rating' | 'price_asc' | 'price_desc';
}

export interface ProStats {
  totalServices: number;
  receivedQuoteRequests: number;
  sentProposals: number;
  confirmedBookings: number;
  completedBookings: number;
  averageRating: number;
  reviewCount: number;
}

