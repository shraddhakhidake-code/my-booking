async function testConcurrency() {
  const requests = Array.from({ length: 50 }, (_, i) =>
    fetch('http://localhost:8080/holds', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-User-Id': `load-user-${i}`
      },
      body: JSON.stringify({ seatIds: ['A4'] })
    }).then((res) => res.status)
  );

  const statuses = await Promise.all(requests);
  const created = statuses.filter((s) => s === 201).length;
  const conflicts = statuses.filter((s) => s === 409).length;
  console.log({ total: statuses.length, won_201: created, rejected_409: conflicts });
}

testConcurrency();
