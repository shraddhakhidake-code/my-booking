import React, { useEffect, useState, useCallback, useRef } from 'react';
import './App.css';

const API_BASE = import.meta.env.VITE_API_BASE || 'http://localhost:8090';

function getOrCreateUserId() {
  let id = localStorage.getItem('seathold_user_id');
  if (!id) {
    id = 'user-' + Math.random().toString(36).substring(2, 10);
    localStorage.setItem('seathold_user_id', id);
  }
  return id;
}

export default function App() {
  const [userId] = useState(getOrCreateUserId);
  const [seats, setSeats] = useState([]);
  const [selectedIds, setSelectedIds] = useState([]);
  const [activeHold, setActiveHold] = useState(null);
  const [clockOffsetMs, setClockOffsetMs] = useState(0);
  const [secondsLeft, setSecondsLeft] = useState(0);
  const [banner, setBanner] = useState({ type: '', text: '' });
  const [isSubmitting, setIsSubmitting] = useState(false);

  const activeHoldRef = useRef(activeHold);
  activeHoldRef.current = activeHold;

  const fetchSeats = useCallback(async () => {
    try {
      const res = await fetch(`${API_BASE}/seats`, {
        headers: { 'X-User-Id': userId }
      });
      if (!res.ok) throw new Error('Server error');
      const data = await res.json();

      if (data.serverTime) {
        const serverMs = new Date(data.serverTime).getTime();
        setClockOffsetMs(serverMs - Date.now());
      }

      setSeats(data.seats || []);

      const myHeld = (data.seats || []).filter(
        (s) => s.status === 'HELD' && s.heldByUserId === userId
      );
      if (myHeld.length > 0 && !activeHoldRef.current) {
        setActiveHold({
          holdId: myHeld[0].holdId,
          expiresAt: myHeld[0].holdExpiresAt
        });
      } else if (myHeld.length === 0 && activeHoldRef.current) {
        setActiveHold(null);
      }

      setSelectedIds((prev) =>
        prev.filter((id) => {
          const seat = (data.seats || []).find((s) => s.id === id);
          return seat && seat.status === 'AVAILABLE';
        })
      );
    } catch {
      setBanner({ type: 'error', text: "Can't connect to the server." });
    }
  }, [userId]);

  useEffect(() => {
    fetchSeats();
    const interval = setInterval(fetchSeats, 2500);
    return () => clearInterval(interval);
  }, [fetchSeats]);

  useEffect(() => {
    if (!activeHold) {
      setSecondsLeft(0);
      return;
    }

    const updateTimer = () => {
      const adjustedNow = Date.now() + clockOffsetMs;
      const expiryMs = new Date(activeHold.expiresAt).getTime();
      const diffSec = Math.max(0, Math.ceil((expiryMs - adjustedNow) / 1000));
      setSecondsLeft(diffSec);

      if (diffSec === 0) {
        setActiveHold(null);
        setBanner({ type: 'warning', text: 'Your time ran out. The seats are free again.' });
        fetchSeats();
      }
    };

    updateTimer();
    const timer = setInterval(updateTimer, 500);
    return () => clearInterval(timer);
  }, [activeHold, clockOffsetMs, fetchSeats]);

  const getLonelySeatWarning = () => {
    if (selectedIds.length === 0) return null;
    const rows = ['A', 'B', 'C', 'D'];
    for (const r of rows) {
      const rowSeats = seats
        .filter((s) => s.rowLetter === r)
        .sort((a, b) => a.seatNumber - b.seatNumber);
      if (rowSeats.length === 0) continue;

      const before = rowSeats.map((s) => s.status !== 'AVAILABLE');
      const after = rowSeats.map(
        (s) => s.status !== 'AVAILABLE' || selectedIds.includes(s.id)
      );

      for (let i = 0; i < rowSeats.length; i++) {
        const wasLonely =
          !before[i] &&
          (i === 0 || before[i - 1]) &&
          (i === rowSeats.length - 1 || before[i + 1]);
        const nowLonely =
          !after[i] &&
          (i === 0 || after[i - 1]) &&
          (i === rowSeats.length - 1 || after[i + 1]);
        if (!wasLonely && nowLonely) {
          return `This would leave seat ${rowSeats[i].id} alone.`;
        }
      }
    }
    return null;
  };

  const toggleSeat = (seat) => {
    if (seat.status !== 'AVAILABLE') return;
    setSelectedIds((prev) => {
      if (prev.includes(seat.id)) {
        return prev.filter((id) => id !== seat.id);
      }
      if (prev.length >= 4) {
        setBanner({ type: 'warning', text: 'Maximum 4 seats allowed.' });
        return prev;
      }
      setBanner({ type: '', text: '' });
      return [...prev, seat.id];
    });
  };

  const handleHold = async () => {
    if (selectedIds.length === 0 || isSubmitting) return;
    setIsSubmitting(true);
    setBanner({ type: '', text: '' });

    try {
      const res = await fetch(`${API_BASE}/holds`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-User-Id': userId
        },
        body: JSON.stringify({ seatIds: selectedIds })
      });
      const data = await res.json();

      if (!res.ok) {
        if (res.status === 409) {
          const match = data.error?.match(/Seat ([A-D][1-8])/);
          const seatLabel = match ? match[1] : selectedIds[0];
          setBanner({
            type: 'error',
            text: `Sorry, seat ${seatLabel} was just taken by someone else.`
          });
        } else {
          setBanner({ type: 'error', text: data.error || 'Could not hold seats.' });
        }
        await fetchSeats();
        return;
      }

      if (data.serverTime) {
        setClockOffsetMs(new Date(data.serverTime).getTime() - Date.now());
      }
      setActiveHold({ holdId: data.holdId, expiresAt: data.expiresAt });
      setSelectedIds([]);
      await fetchSeats();
    } catch {
      setBanner({ type: 'error', text: "Can't connect to the server." });
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleConfirm = async () => {
    if (!activeHold || isSubmitting) return;
    setIsSubmitting(true);

    try {
      const res = await fetch(`${API_BASE}/holds/${activeHold.holdId}/confirm`, {
        method: 'POST',
        headers: { 'X-User-Id': userId }
      });

      if (res.status === 410) {
        setActiveHold(null);
        setBanner({ type: 'warning', text: 'Your time ran out. The seats are free again.' });
        await fetchSeats();
        return;
      }

      if (!res.ok) {
        const data = await res.json();
        setBanner({ type: 'error', text: data.error || 'Confirmation failed.' });
        return;
      }

      setActiveHold(null);
      setBanner({ type: 'success', text: 'Booking confirmed!' });
      await fetchSeats();
    } catch {
      setBanner({ type: 'error', text: "Can't connect to the server." });
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleCancelHold = async () => {
    if (!activeHold || isSubmitting) return;
    setIsSubmitting(true);
    try {
      await fetch(`${API_BASE}/holds/${activeHold.holdId}`, {
        method: 'DELETE',
        headers: { 'X-User-Id': userId }
      });
      setActiveHold(null);
      setBanner({ type: '', text: '' });
      await fetchSeats();
    } catch {
      setBanner({ type: 'error', text: "Can't connect to the server." });
    } finally {
      setIsSubmitting(false);
    }
  };

  const lonelyWarning = getLonelySeatWarning();
  const formatTime = (sec) => `${Math.floor(sec / 60)}:${String(sec % 60).padStart(2, '0')}`;

  return (
    <div className="container">
      <h1>Rangmanch Studio Theatre</h1>
      <p className="subtitle">User ID: <code>{userId}</code></p>

      {banner.text && <div className={`banner ${banner.type}`}>{banner.text}</div>}
      {lonelyWarning && <div className="banner warning">{lonelyWarning}</div>}

      <div className="legend">
        <span><i className="box available" /> Available</span>
        <span><i className="box selected" /> Selected</span>
        <span><i className="box held-me" /> Held by me</span>
        <span><i className="box held-other" /> Held by others</span>
        <span><i className="box booked" /> Booked</span>
      </div>

      <div className="screen">SCREEN</div>

      <div className="grid">
        {['A', 'B', 'C', 'D'].map((row) => (
          <div key={row} className="seat-row">
            <span className="row-label">{row}</span>
            {seats
              .filter((s) => s.rowLetter === row)
              .sort((a, b) => a.seatNumber - b.seatNumber)
              .map((seat) => {
                let stateClass = 'available';
                if (seat.status === 'BOOKED') stateClass = 'booked';
                else if (seat.status === 'HELD') {
                  stateClass = seat.heldByUserId === userId ? 'held-me' : 'held-other';
                } else if (selectedIds.includes(seat.id)) {
                  stateClass = 'selected';
                }

                return (
                  <button
                    key={seat.id}
                    className={`seat ${stateClass}`}
                    disabled={seat.status !== 'AVAILABLE'}
                    onClick={() => toggleSeat(seat)}
                    aria-label={`Seat ${seat.id}, price ₹${seat.price}, ${stateClass}`}
                  >
                    <span className="seat-id">{seat.id}</span>
                    <span className="seat-price">₹{seat.price}</span>
                  </button>
                );
              })}
          </div>
        ))}
      </div>

      <div className="controls">
        <button
          className="btn primary"
          disabled={selectedIds.length === 0 || isSubmitting}
          onClick={handleHold}
        >
          Hold ({selectedIds.length})
        </button>

        {activeHold && (
          <>
            <span className="timer">{formatTime(secondsLeft)} left</span>
            <button
              className="btn confirm"
              disabled={isSubmitting}
              onClick={handleConfirm}
            >
              Confirm
            </button>
            <button
              className="btn secondary"
              disabled={isSubmitting}
              onClick={handleCancelHold}
            >
              Release
            </button>
          </>
        )}
      </div>
    </div>
  );
}
