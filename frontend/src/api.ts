export const API_BASE = import.meta.env.VITE_API_BASE || '/api/v1'
const TOKEN_KEY = 'railsync.accessToken'

export const getToken = () => localStorage.getItem(TOKEN_KEY)
export const setToken = (value: string | null) => value ? localStorage.setItem(TOKEN_KEY, value) : localStorage.removeItem(TOKEN_KEY)

export async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  if (options.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  const response = await fetch(`${API_BASE}${path}`, { ...options, headers })
  if (!response.ok) {
    let message = `${response.status} ${response.statusText}`
    try {
      const body = await response.json() as { message?: string }
      if (body.message) message = body.message
    } catch { /* keep HTTP status text */ }
    throw new Error(message)
  }
  if (response.status === 204) return undefined as T
  return response.json() as Promise<T>
}

export interface UserProfile { id: string; email: string; fullName: string; role: 'PASSENGER' | 'ADMIN' }
export interface AuthResponse { tokenType: string; accessToken: string; expiresInSeconds: number; profile: UserProfile }
export interface Train {
  trainId: string; trainNumber: string; trainName: string; journeyDate: string
  originCode: string; originName: string; destinationCode: string; destinationName: string
  originStopOrder: number; destinationStopOrder: number; departureTime: string; arrivalTime: string
  journeyDurationMinutes: number; travelClasses: string[]
}
export interface RouteStop { stopOrder: number; stationCode: string; stationName: string; arrivalTime?: string; departureTime?: string; dayOffset: number }
export type SeatStatus = 'AVAILABLE' | 'HELD' | 'BOOKED'
export interface Seat { seatId: string; seatNumber: string; berthType: string; layoutRow: number; layoutColumn: number; status: SeatStatus }
export interface Coach { coachId: string; coachCode: string; travelClass: string; coachOrder: number; seats: Seat[] }
export interface Booking { bookingId: string; status: string; journeyDate: string; fromStopOrder: number; toStopOrder: number; holdExpiresAt?: string; seats: { seatId: string; seatNumber: string; passengerName: string; state: string }[] }
export interface Payment { paymentId: string; bookingId: string; providerReference: string; amount: number; currency: string; status: string; createdAt: string; updatedAt: string }
export interface AssistantReply {
  provider: string; explanation: string
  parsedRequest?: { originCode: string; destinationCode: string; journeyDate: string; passengerCount: number; berthPreference: string; adjacentSeats: boolean }
  recommendations: { trainId: string; trainNumber: string; trainName: string; originCode: string; destinationCode: string; departureTime: string; arrivalTime: string; durationMinutes: number; travelClass: string; reason: string; seatSuggestions: { seatId: string; coachCode: string; seatNumber: string; berthType: string }[] }[]
}
export interface AdminSummary { registeredUsers: number; trains: number; seats: number; bookings: number; heldBookings: number; confirmedBookings: number; payments: number; recentBookings: { trainNumber: string; journeyDate: string; status: string; passengerEmail: string; createdAt: string }[] }

export function login(email: string, password: string) {
  return api<AuthResponse>('/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) })
}
export function register(email: string, password: string, fullName: string) {
  return api<AuthResponse>('/auth/register', { method: 'POST', body: JSON.stringify({ email, password, fullName }) })
}
