<?php
error_reporting(0);
ini_set('display_errors', 0);

// Set headers here, not in db_config
header('Content-Type: application/json');
header('Access-Control-Allow-Origin: *');

require_once 'db_config.php';

$action = $_POST['action'] ?? '';
$role   = $_POST['role']   ?? '';

$allowed = ['admin', 'driver', 'passenger'];
if (!in_array($role, $allowed)) {
    echo json_encode(['success' => false, 'message' => 'Invalid role.']);
    exit;
}

$table = $role . 's';

// REGISTER
if ($action === 'register') {
    $name  = trim($_POST['full_name'] ?? '');
    $email = trim($_POST['email']     ?? '');
    $phone = trim($_POST['phone']     ?? '');
    $pass  = $_POST['password']       ?? '';

    if (!$name || !$email || !$pass) {
        echo json_encode(['success' => false, 'message' => 'Name, email and password are required.']);
        exit;
    }

    if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
        echo json_encode(['success' => false, 'message' => 'Invalid email format.']);
        exit;
    }

    $hashed = password_hash($pass, PASSWORD_BCRYPT);
    $conn = getDB();
    
    // Check if connection returned an error
    if (is_array($conn) && isset($conn['error'])) {
        echo json_encode(['success' => false, 'message' => $conn['error']]);
        exit;
    }

    if ($role === 'driver') {
        $license = trim($_POST['license_number'] ?? '');
        $vehicle = trim($_POST['vehicle_number'] ?? '');
        $route   = trim($_POST['route']          ?? '');
        $stmt = $conn->prepare("INSERT INTO drivers (full_name, email, phone, license_number, vehicle_number, route, password) VALUES (?,?,?,?,?,?,?)");
        $stmt->bind_param('sssssss', $name, $email, $phone, $license, $vehicle, $route, $hashed);

    } elseif ($role === 'passenger') {
        $address = trim($_POST['address'] ?? '');
        $stmt = $conn->prepare("INSERT INTO passengers (full_name, email, phone, address, password) VALUES (?,?,?,?,?)");
        $stmt->bind_param('sssss', $name, $email, $phone, $address, $hashed);

    } else {
        $stmt = $conn->prepare("INSERT INTO admins (full_name, email, phone, password) VALUES (?,?,?,?)");
        $stmt->bind_param('ssss', $name, $email, $phone, $hashed);
    }

    if ($stmt->execute()) {
        echo json_encode(['success' => true, 'message' => 'Account created! Please login.']);
    } else {
        if ($conn->errno === 1062) {
            echo json_encode(['success' => false, 'message' => 'This email is already registered.']);
        } else {
            echo json_encode(['success' => false, 'message' => 'Registration failed: ' . $conn->error]);
        }
    }
    $stmt->close();
    $conn->close();

// LOGIN
} elseif ($action === 'login') {
    $email = trim($_POST['email'] ?? '');
    $pass  = $_POST['password']   ?? '';

    if (!$email || !$pass) {
        echo json_encode(['success' => false, 'message' => 'Email and password are required.']);
        exit;
    }

    $conn = getDB();
    $conn = getDB();
if ($conn === null || $conn === false) {
    echo json_encode(['success' => false, 'message' => 'Database connection failed. Please check that MySQL is running.']);
    exit;
}
    
    // Check if connection returned an error
    if (is_array($conn) && isset($conn['error'])) {
        echo json_encode(['success' => false, 'message' => $conn['error']]);
        exit;
    }

    // Select extra fields for driver
    if ($role === 'driver') {
        $stmt = $conn->prepare("SELECT id, full_name, password, route, vehicle_number FROM drivers WHERE email = ?");
    } else {
        $stmt = $conn->prepare("SELECT id, full_name, password FROM $table WHERE email = ?");
    }

    $stmt->bind_param('s', $email);
    $stmt->execute();
    $result = $stmt->get_result();

    if ($result->num_rows === 1) {
        $user = $result->fetch_assoc();

        if (password_verify($pass, $user['password'])) {

            $response = [
                'success' => true,
                'message' => 'Login successful!',
                'id'      => $user['id'],
                'name'    => $user['full_name'],
                'role'    => $role
            ];

            // Add driver-specific fields
            if ($role === 'driver') {
                $response['route']          = $user['route']          ?? '';
                $response['vehicle_number'] = $user['vehicle_number'] ?? '';
            }

            echo json_encode($response);

        } else {
            echo json_encode(['success' => false, 'message' => 'Incorrect password.']);
        }
    } else {
        echo json_encode(['success' => false, 'message' => 'No account found with this email.']);
    }
    $stmt->close();
    $conn->close();

} else {
    echo json_encode(['success' => false, 'message' => 'Invalid action.']);
}
?>