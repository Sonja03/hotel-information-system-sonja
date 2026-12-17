import * as LucideIcons from "lucide-react-native";

export type LucideIconName = keyof typeof LucideIcons;

export interface LoginRequest {
  email: string;
  password: string;
}

export const USER_ROLES = ["MANAGER", "AGENT", "OPERATIONAL_WORKER"] as const;

export type UserRole = (typeof USER_ROLES)[number];

export interface AuthenticationResponse {
  email: string;
  role: UserRole;
  token: string;
}

export interface OAuthLoginResponse {
  accessToken: string;
}

export interface ApiErrorViolation {
  field: string;
  message: string;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  code: string;
  message: string;
  path: string;
  violations: ApiErrorViolation[];
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type ReservationStatus =
  | "DRAFT"
  | "PENDING_DEPOSIT"
  | "CONFIRMED"
  | "CHECKED_IN"
  | "CHECKED_OUT"
  | "CANCELLED"
  | "EXPIRED"
  | "NO_SHOW";

export interface ReservationDetails {
  reservationId: number;
  apartmentId: number;
  apartmentName: string;
  checkInDate: string;
  checkOutDate: string;
  nights: number;
  guestCount: number;
  adultCount: number;
  childCount: number;
  confirmationCode: string;
  nightlyRate: string;
  totalPrice: string;
  note: string | null;
  status: ReservationStatus;
  createdByUserId: number;
  checkInClaimedByUserId: number | null;
  checkInClaimedAt: string | null;
  checkedInByUserId: number | null;
  checkedInAt: string | null;
  checkedOutByUserId: number | null;
  checkedOutAt: string | null;
  version: number;
  createdAt: string;
  updatedAt: string;
  contact?: BookingContact | null;
  depositDueAt?: string | null;
  reservationGroupId?: number | null;
  reservationGroupCode?: string | null;
}

export const BOOKING_SOURCES = [
  "RECEPTION", "WALK_IN", "PHONE", "EMAIL", "HOTEL_WEBSITE", "BOOKING_COM", "EXPEDIA", "AGENCY", "COMPANY",
] as const;
export type BookingSource = typeof BOOKING_SOURCES[number];

export type BookingContact = {
  source: BookingSource;
  holderName: string;
  phone?: string;
  email?: string;
  payerName?: string;
  externalReference?: string;
  expectedArrival?: string;
  expectedDeparture?: string;
  specialRequests?: string;
  rateOverrideReason?: string;
};

export interface AvailableApartment {
  apartmentId: number;
  name: string;
  address: string;
  floor: number;
  apartmentTypeId: number;
  apartmentTypeName: string;
  capacity: number;
  defaultNightlyRate: string;
}

export interface ReservationCreateRequest {
  waitlistId?: number;
  apartmentId: number;
  checkInDate: string;
  checkOutDate: string;
  adultCount: number;
  childCount: number;
  nightlyRate?: string | null;
  ratePlanId: number;
  stayPackageId?: number | null;
  promotionCode?: string | null;
  voucherCode?: string | null;
  extraServices?: ExtraServiceSelectionRequest[];
  depositRequired?: string | null;
  note?: string | null;
  contact?: BookingContact;
  expectedTotal?: string;
  depositDueAt?: string;
}

export interface ExtraServiceSelectionRequest {
  extraServiceId: number;
  quantity: number;
}

export type BoardType = "ROOM_ONLY" | "BED_AND_BREAKFAST" | "HALF_BOARD" | "FULL_BOARD";
export type PricingUnit = "PER_STAY" | "PER_NIGHT";

export interface RatePlan {
  ratePlanId: number;
  name: string;
  boardType: BoardType;
  boardSupplementPerNight: number;
  cancellationPolicyId?: number | null;
  cancellationPolicyName?: string | null;
}

export interface StayPackage {
  stayPackageId: number;
  name: string;
  description: string | null;
  price: number;
}

export interface ExtraService {
  extraServiceId: number;
  name: string;
  description: string | null;
  price: number;
  pricingUnit: PricingUnit;
}

export interface BookingCatalog {
  ratePlans: RatePlan[];
  stayPackages: StayPackage[];
  extraServices: ExtraService[];
  cancellationPolicies?: CancellationPolicy[];
}

export interface ReservationExtraService {
  reservationExtraServiceId: number | null;
  serviceName: string;
  pricingUnit: PricingUnit;
  unitPrice: number;
  quantity: number;
  total: number;
}

export interface ReservationPricing {
  reservationId: number | null;
  nights: number;
  accommodationTotal: number;
  ratePlanName: string;
  boardType: BoardType;
  boardTotal: number;
  packageName: string | null;
  packageTotal: number;
  extraServices: ReservationExtraService[];
  extrasTotal: number;
  promotionCode: string | null;
  promotionDiscount: number;
  voucherCode: string | null;
  voucherAmount: number;
  totalDue: number;
  depositRequired: number;
  depositDueAt?: string | null;
}

export interface ReservationStayUpdateRequest {
  checkOutDate: string;
  checkInDate?: string;
  apartmentId?: number;
  reason?: string;
  expectedVersion?: number;
}

export interface ReservationStatusUpdateRequest {
  status: "CANCELLED" | "NO_SHOW";
  reason: string;
  expectedPenalty?: string;
}

export interface ReservationStatusHistory {
  reservationStatusHistoryId: number;
  status: ReservationStatus;
  reason: string | null;
  changedByUserId: number | null;
  changedAt: string;
}

export type TaskStatus =
  | "NEW"
  | "ASSIGNED"
  | "IN_PROGRESS"
  | "BLOCKED"
  | "COMPLETED"
  | "CANCELLED";

export type TaskPriority = "LOW" | "NORMAL" | "HIGH" | "URGENT";

export type WorkerAvailabilityStatus =
  | "OFF_DUTY"
  | "UNAVAILABLE"
  | "ON_BREAK"
  | "AVAILABLE"
  | "BUSY"
  | "ON_LEAVE";

export type LeaveRequestStatus = "PENDING" | "APPROVED" | "REJECTED" | "CANCELLED";

export interface Specialization {
  id: number;
  code: string;
  name: string;
}

export interface CheckOutResponse {
  reservationId: number;
  reservationStatus: "CHECKED_OUT";
  apartmentId: number;
  apartmentStatus: "DIRTY";
  checkedOutByUserId: number;
  checkedOutAt: string;
  cleaningTaskId: number;
}

export interface TaskHistory {
  id: number;
  fromStatus: TaskStatus | null;
  toStatus: TaskStatus;
  actorId: number;
  reason: string;
  changedAt: string;
}

export type TaskStatusHistory = TaskHistory;

export interface OperationalTask {
  taskId: number;
  specializationId: number;
  specializationCode: string;
  apartmentId: number | null;
  reservationId: number | null;
  assignedWorkerId: number | null;
  title: string;
  description: string | null;
  priority: TaskPriority;
  status: TaskStatus;
  createdAt: string;
  updatedAt: string;
  apartmentName?: string | null;
}

export interface TaskAttachment {
  id: number;
  originalName: string;
  contentType: string;
  sizeBytes: number;
  uploadedBy: number;
  uploadedAt: string;
  downloadUrl: string;
}

export interface BreakPeriod {
  breakPeriodId: number;
  startedAt: string;
  endedAt: string | null;
}

export interface AttendanceSession {
  attendanceSessionId: number;
  workerId: number;
  clockedInAt: string;
  clockedOutAt: string | null;
  breaks: BreakPeriod[];
}

export interface WorkerAvailability {
  workerId: number;
  role: UserRole;
  name: string;
  surname: string;
  status: WorkerAvailabilityStatus;
  attendanceSessionId: number | null;
  clockedInAt: string | null;
  breakStartedAt: string | null;
  availabilityOverrideId: number | null;
  unavailableUntil: string | null;
  unavailabilityReason: string | null;
  leaveRequestId: number | null;
  leaveEndDate: string | null;
  leaveReason: string | null;
}

export interface AvailabilityOverride {
  availabilityOverrideId: number;
  workerId: number;
  startsAt: string;
  endsAt: string | null;
  reason: string;
  createdByUserId: number;
  createdAt: string;
  clearedAt: string | null;
  clearedByUserId: number | null;
}

export interface LeaveRequest {
  leaveRequestId: number;
  workerId: number;
  workerRole: UserRole;
  workerName: string;
  workerSurname: string;
  startDate: string;
  endDate: string;
  reason: string;
  status: LeaveRequestStatus;
  createdAt: string;
  decidedBy: number | null;
  decidedAt: string | null;
  decisionReason: string | null;
  cancelledBy: number | null;
  cancelledAt: string | null;
}

export interface NotificationItem {
  notificationId: number;
  type: string;
  title: string;
  body: string;
  createdAt: string;
  readAt: string | null;
  taskId: number | null;
}

export interface UserProfile {
  userId: number;
  name: string;
  surname: string;
  jmbg: string;
  email: string;
  address: string;
  role: UserRole;
}

export type TodayReservationKind = "arrival" | "departure" | "arrivalAndDeparture";

export interface TodayAgendaItem {
  reservation: ReservationDetails;
  kind: TodayReservationKind;
}

export interface AgentDashboardData {
  today: string;
  profile: UserProfile;
  arrivals: number;
  departures: number;
  checkedIn: number;
  newTasks: number | null;
  blockedTasks: number | null;
  unreadNotifications: number | null;
  agenda: TodayAgendaItem[];
}

export type ApartmentOperationalStatus =
  | "READY"
  | "DIRTY"
  | "CLEANING"
  | "MAINTENANCE";

export type ApartmentEffectiveStatus =
  | ApartmentOperationalStatus
  | "OUT_OF_ORDER";

export type ApartmentType = {
  apartmentTypeId: number;
  name: string;
  description: string | null;
  capacity: number;
  defaultNightlyRate: string | number;
  active: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
};

export type ApartmentPicture = {
  pictureId: number;
  url: string;
  displayOrder: number;
  createdAt: string;
};

export type ApartmentDetails = {
  apartmentId: number;
  name: string;
  address: string;
  floor: number;
  type: ApartmentType;
  operationalStatus: ApartmentOperationalStatus;
  effectiveStatus: ApartmentEffectiveStatus;
  active: boolean;
  version: number;
  createdAt: string;
  updatedAt: string;
  pictures: ApartmentPicture[];
};

export type ApartmentStatusHistory = {
  apartmentStatusHistoryId: number;
  status: ApartmentOperationalStatus;
  reason: string;
  changedByUserId: number;
  changedAt: string;
};

export type ApartmentUnavailability = {
  apartmentUnavailabilityId: number;
  startDate: string;
  endDate: string;
  reason: string;
  createdByUserId: number;
  createdAt: string;
};

export interface OtpSendRequest {
	email: string;
}

export interface OtpVerifyRequest {
	email: string;
	otp: string;
}

export interface ResetPasswordRequest {
	email: string;
	newPassword: string;
	confirmPassword: string;
  otp: string;
}


export type GuestGender = "Male" | "Female";

export interface GuestRequest {
  citizenId: string;
  local: boolean;
  personalDocumentUrl: string | null;
  name: string;
  surname: string;
  gender: GuestGender;
  phoneNumber: string | null;
  birthDate: string;
  birthPlace: string;
  birthMunicipality: string | null;
  birthCountry: string;
  address: string;
  citizenship: string | null;
  passportNumber: string | null;
  passportIssuedDate: string | null;
  visaType: string | null;
  visaNumber: string | null;
  permittedResidenceDate: string | null;
  entryDate: string | null;
  entryPlace: string | null;
}

export interface Guest extends GuestRequest {
  guestId: number;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface ReservationGuest {
  reservationGuestId: number;
  primaryGuest: boolean;
  addedByUserId: number;
  addedAt: string;
  guest: Guest;
}

export type AddReservationGuestRequest =
  | {
      existingGuestId: number;
      guest: null;
      primaryGuest: boolean;
    }
  | {
      existingGuestId: null;
      guest: GuestRequest;
      primaryGuest: boolean;
    };

export interface UpdateReservationGuestRequest {
  guest: GuestRequest;
  primaryGuest: boolean;
}

export type CheckInClaimAction = "CLAIMED" | "RELEASED" | "TAKEN_OVER";

export interface CheckInClaimResponse {
  reservationId: number;
  claimedByUserId: number | null;
  claimedByName: string | null;
  claimedAt: string | null;
}

export interface CheckInClaimHistoryResponse {
  historyId: number;
  action: CheckInClaimAction;
  previousClaimedByUserId: number | null;
  claimedByUserId: number | null;
  performedByUserId: number;
  performedAt: string;
}

export interface CheckInResponse {
  reservation: ReservationDetails;
  guestBookEntriesCreated: number;
  checkedInByUserId: number;
  checkedInAt: string;
}

export type PaymentType = "PAYMENT" | "CORRECTION" | "REVERSAL" | "REFUND";
export type PaymentMethod = "CASH" | "CARD" | "BANK_TRANSFER" | "OTHER";

export type PaymentStatus = "UNPAID" | "PARTIALLY_PAID" | "PAID";

export interface Payment {
  paymentId: number;
  reservationId: number;
  type: PaymentType;
  method?: PaymentMethod | null;
  amount: string;
  referencedPaymentId: number | null;
  reference: string | null;
  reason: string | null;
  recordedByUserId: number;
  recordedAt: string;
  payerId?: number | null;
  payerName?: string | null;
}

export interface PaymentSummary {
  reservationId: number;
  totalDue: string;
  netPaid: string;
  outstandingBalance: string;
  refundDue: string;
  status: PaymentStatus;
  penaltyAmount?: string;
  retainedAmount?: string;
}

export interface DemoReceipt {
  demoReceiptId: number;
  reservationId: number;
  receiptNumber: string;
  issuedAt: string;
  issuedByUserId: number;
  hotelName: string;
  hotelAddress: string;
  hotelTaxId: string;
  apartmentName: string;
  primaryGuestName: string;
  checkInDate: string;
  checkOutDate: string;
  nights: number;
  nightlyRate: string;
  totalAmount: string;
  vatAmount: string;
  currency: string;
  pdfSha256: string;
  pdfDownloadPath: string;
  payers?: ReceiptPayerLine[];
}

export interface ReceiptPayerLine {
  name: string;
  taxId: string | null;
  charges: string[];
  amount: string;
  paid: string;
}

export interface RecordPaymentRequest {
  amount: string;
  reference?: string | null;
  note?: string | null;
  method: PaymentMethod;
  payerId?: number | null;
}

export interface RefundPaymentRequest {
  amount: string;
  reason: string;
  reference?: string | null;
}

export interface CorrectPaymentRequest {
  amount: string;
  reason: string;
}

export interface ReversePaymentRequest {
  reason: string;
}

export interface MenuItemProps {
  id: string;
  icon: LucideIconName;
  text: string;
  onPressMenuItem: () => void;
}

export interface MenuSectionProps {
  title: string;
  items: MenuItemProps[];
}

export interface ProfileData {
  name: string;
  surname: string;
  jmbg: string;
  email: string;
}

export interface StoreDTO {
	name: string;
	address: string;
	activity: string;
	activityCode: string;
	jib: string;
}

// ================ Notification ===================
export interface PushNotificationTokenRequest {
    token: string;
	platform: 'android' | 'ios';
}

export interface ToggleNotificationRequest {
    pushToken: string;
	enabled: boolean;
}

export interface UnregisterPushNotificationTokenRequest {
    token: string;
}

// ================ Settings =====================
export interface AppErrorDTO {
	note: string;
}

// Group reservations
export type ReservationGroupStatus = "BLOCKED" | "NEEDS_REVIEW" | "CONFIRMED" | "RELEASED";

export interface GroupRoomRequest {
  apartmentId: number;
  adultCount: number;
  childCount: number;
  ratePlanId: number;
  stayPackageId?: number | null;
}

export interface CreateReservationGroupRequest {
  name: string;
  contactName: string;
  contactPhone?: string;
  contactEmail?: string;
  bookingSource?: BookingSource;
  checkInDate: string;
  checkOutDate: string;
  blockExpiresAt?: string;
  note?: string;
  rooms: GroupRoomRequest[];
}

export interface ReservationGroupRoom {
  groupRoomId: number;
  apartmentId: number;
  apartmentName: string;
  apartmentTypeName: string;
  capacity: number;
  adultCount: number;
  childCount: number;
  ratePlanId: number;
  ratePlanName: string;
  stayPackageId: number | null;
  stayPackageName: string | null;
  reservationId: number | null;
  confirmationCode: string | null;
  reservationStatus: ReservationStatus | null;
  totalDue: number | null;
  available: boolean;
}

export interface ReservationGroup {
  groupId: number;
  groupCode: string;
  name: string;
  contactName: string;
  contactPhone: string | null;
  contactEmail: string | null;
  bookingSource: BookingSource;
  checkInDate: string;
  checkOutDate: string;
  nights: number;
  status: ReservationGroupStatus;
  blockExpiresAt: string | null;
  note: string | null;
  reviewReason: string | null;
  roomCount: number;
  guestCount: number;
  totalDue: number | null;
  rooms: ReservationGroupRoom[];
  version: number;
  createdAt: string;
}

export interface ReservationGroupQuote {
  groupId: number;
  rooms: { apartmentId: number; apartmentName: string; available: boolean; pricing: ReservationPricing | null; problem: string | null }[];
  totalDue: number;
  allAvailable: boolean;
}

export interface ConfirmReservationGroupRequest {
  depositPerRoom?: string;
  depositDueAt?: string;
  expectedTotal?: string;
  expectedVersion?: number;
}

// Offers and guest e-mails
export type ReservationOfferStatus = "DRAFT" | "SENT" | "ACCEPTED" | "DECLINED" | "EXPIRED";
export type GuestEmailStatus = "SENT" | "FAILED" | "LOGGED";

export interface GuestEmail {
  emailId: number;
  kind: "OFFER" | "RESERVATION_CONFIRMATION";
  offerId: number | null;
  reservationId: number | null;
  recipient: string;
  subject: string;
  body: string;
  channel: "SMTP" | "SES" | "LOG";
  status: GuestEmailStatus;
  errorMessage: string | null;
  sentByUserId: number;
  createdAt: string;
}

export interface ReservationOfferOption {
  optionId: number;
  optionNumber: number;
  label: string | null;
  apartmentId: number;
  apartmentName: string;
  apartmentTypeName: string;
  checkInDate: string;
  checkOutDate: string;
  nights: number;
  adultCount: number;
  childCount: number;
  quotedTotal: number;
  quotedDeposit: number;
  pricing: ReservationPricing;
  booking: ReservationCreateRequest;
  createdAt: string;
  arrivalPassed: boolean;
}

export interface ReservationOffer {
  offerId: number;
  offerCode: string;
  status: ReservationOfferStatus;
  lapsed: boolean;
  guestName: string;
  guestEmail: string | null;
  guestPhone: string | null;
  bookingSource: BookingSource;
  validUntil: string;
  note: string | null;
  closeReason: string | null;
  acceptedOptionId: number | null;
  reservationId: number | null;
  confirmationCode: string | null;
  options: ReservationOfferOption[];
  lastEmail: GuestEmail | null;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateReservationOfferRequest {
  guestName: string;
  guestEmail?: string;
  guestPhone?: string;
  bookingSource?: BookingSource;
  validUntil: string;
  note?: string;
  options: { label?: string; booking: ReservationCreateRequest }[];
}

// Cancellation terms and settlement
export interface CancellationPolicy {
  cancellationPolicyId: number;
  name: string;
  description: string | null;
  freeCancellationDays: number;
  lateCancellationPercent: number;
  noShowPercent: number;
  nonRefundable: boolean;
  defaultPolicy: boolean;
  active: boolean;
}

export interface CancellationQuote {
  reservationId: number;
  closingStatus: ReservationStatus;
  settled: boolean;
  policyName: string | null;
  terms: string | null;
  daysBeforeArrival: number;
  freeOfCharge: boolean;
  penaltyPercent: number;
  reservationTotal: number;
  penaltyAmount: number;
  netPaid: number;
  retainedAmount: number;
  refundDue: number;
  debt: number;
  payers: CancellationPayerSettlement[];
}

/** One payer's part of a cancellation; debts and refunds are never offset between payers. */
export interface CancellationPayerSettlement {
  payerId: number | null;
  name: string;
  primary: boolean;
  penaltyShare: number;
  paid: number;
  retainedAmount: number;
  refundDue: number;
  debt: number;
}

// Split billing
export type PayerType = "GUEST" | "COMPANY" | "AGENCY" | "OTHER";
export type ChargeCategory = "ACCOMMODATION" | "BOARD" | "PACKAGE" | "EXTRAS";
export const CHARGE_CATEGORIES: ChargeCategory[] = ["ACCOMMODATION", "BOARD", "PACKAGE", "EXTRAS"];

export interface ReservationPayer {
  payerId: number;
  name: string;
  payerType: PayerType;
  taxId: string | null;
  email: string | null;
  address: string | null;
  primary: boolean;
}

export interface ReservationPayerRequest {
  name: string;
  payerType: PayerType;
  taxId?: string;
  email?: string;
  address?: string;
  primary: boolean;
}

export interface BillSplit {
  reservationId: number;
  total: number;
  netPaid: number;
  balance: number;
  settled: boolean;
  charges: Record<ChargeCategory, number>;
  payers: {
    payerId: number | null;
    name: string;
    payerType: PayerType;
    primary: boolean;
    categories: ChargeCategory[];
    due: number;
    paid: number;
    balance: number;
  }[];
}
