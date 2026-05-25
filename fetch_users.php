<?php


require_once 'db_config.php';

$role = $_GET['role'] ?? '';

$allowed = ['admin', 'driver', 'passenger'];
if (!in_array($role, $allowed)) {
    echo json_encode(['error' => 'Invalid role']);
    exit;
}

$conn = getDB();
$users = [];

if ($role === 'driver') {
    // Fetch driver-specific columns
    $result = $conn->query("SELECT id, full_name, email, phone, license_number, vehicle_number, route, created_at FROM drivers ORDER BY created_at DESC");
    while ($row = $result->fetch_assoc()) {
        $users[] = $row;
    }

} elseif ($role === 'passenger') {
    // Fetch passenger-specific columns
    $result = $conn->query("SELECT id, full_name, email, phone, address, created_at FROM passengers ORDER BY created_at DESC");
    while ($row = $result->fetch_assoc()) {
        $users[] = $row;
    }

} else {
    // Admin
    $result = $conn->query("SELECT id, full_name, email, phone, created_at FROM admins ORDER BY created_at DESC");
    while ($row = $result->fetch_assoc()) {
        $users[] = $row;
    }
}

$conn->close();


echo json_encode($users);
?>