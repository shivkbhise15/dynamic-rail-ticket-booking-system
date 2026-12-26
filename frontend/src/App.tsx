import { Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { AuthProvider, useAuth } from './auth'
import { Shell } from './components/Shell'
import { AdminPage } from './pages/AdminPage'
import { AssistantPage } from './pages/AssistantPage'
import { BookingsPage } from './pages/BookingsPage'
import { ConfirmationPage } from './pages/ConfirmationPage'
import { LoginPage } from './pages/LoginPage'
import { PassengerPage } from './pages/PassengerPage'
import { PaymentPage } from './pages/PaymentPage'
import { SearchPage } from './pages/SearchPage'
import { SeatSelectionPage } from './pages/SeatSelectionPage'

export default function App() {
  return <AuthProvider><Routes>
    <Route path="/login" element={<LoginPage/>}/>
    <Route element={<RequireAuth/>}>
      <Route element={<Shell/>}>
        <Route index element={<SearchPage/>}/>
        <Route path="trains/:trainId/seats" element={<SeatSelectionPage/>}/>
        <Route path="booking/passengers" element={<PassengerPage/>}/>
        <Route path="booking/payment/:bookingId" element={<PaymentPage/>}/>
        <Route path="booking/confirmation/:bookingId" element={<ConfirmationPage/>}/>
        <Route path="bookings" element={<BookingsPage/>}/>
        <Route path="assistant" element={<AssistantPage/>}/>
        <Route path="admin" element={<RequireAdmin/>}/>
      </Route>
    </Route>
    <Route path="*" element={<Navigate to="/" replace/>}/>
  </Routes></AuthProvider>
}

function RequireAuth() {
  const { user, loading } = useAuth()
  if (loading) return <div className="grid min-h-screen place-items-center text-sm text-ink/50">Loading RailSync…</div>
  return user ? <Outlet/> : <Navigate to="/login" replace/>
}

function RequireAdmin() {
  const { user } = useAuth()
  return user?.role === 'ADMIN' ? <AdminPage/> : <Navigate to="/" replace/>
}
