<?php


header('Content-Type: application/json');
header('Access-Control-Allow-Origin: *');

require_once 'db_config.php';

$action = $_GET['action'] ?? $_POST['action'] ?? '';
$conn   = getDB();

switch ($action) {

    
    //  GET DRIVERS
    
    case 'get_drivers':
        $result = $conn->query("SELECT id, full_name, email, phone, license_number, vehicle_number, route, created_at FROM drivers ORDER BY created_at DESC");
        $rows = [];
        while ($row = $result->fetch_assoc()) $rows[] = $row;
        echo json_encode($rows);
        break;

    
    //  GET PASSENGERS
    
    case 'get_passengers':
        $result = $conn->query("SELECT id, full_name, email, phone, address, created_at FROM passengers ORDER BY created_at DESC");
        $rows = [];
        while ($row = $result->fetch_assoc()) $rows[] = $row;
        echo json_encode($rows);
        break;

    
    //  GET ROUTES (summary list)
    
    case 'get_routes':
        $result = $conn->query("SELECT id, route_name, start_point, end_point, stops, distance_km, total_points, stop_count, created_at FROM routes ORDER BY created_at DESC");
        $rows = [];
        while ($row = $result->fetch_assoc()) {
            // For the list view, we might want to decode the stops JSON to get stop count
            $stopsData = json_decode($row['stops'], true);
            $row['actual_stops'] = is_array($stopsData) ? count(array_filter($stopsData, function($stop) {
                return isset($stop['is_stop']) && $stop['is_stop'] === true;
            })) : 0;
            $rows[] = $row;
        }
        echo json_encode($rows);
        break;

    
    //  GET ROUTE DETAILS (full data for editing)
    
    case 'get_route_details':
        $id = intval($_GET['id'] ?? 0);
        if (!$id) {
            echo json_encode(['success' => false, 'message' => 'Route ID required']);
            break;
        }
        
        $stmt = $conn->prepare("SELECT id, route_name, start_point, end_point, stops, distance_km, total_points, stop_count FROM routes WHERE id = ?");
        $stmt->bind_param('i', $id);
        $stmt->execute();
        $result = $stmt->get_result();
        
        if ($row = $result->fetch_assoc()) {
            // Decode the stops JSON which contains all route points with stop indicators
            $row['stops_data'] = json_decode($row['stops'], true);
            echo json_encode(['success' => true, 'data' => $row]);
        } else {
            echo json_encode(['success' => false, 'message' => 'Route not found']);
        }
        break;

    
    //  GET COUNTS (for stats cards)
    
    case 'get_counts':
        $drivers    = $conn->query("SELECT COUNT(*) as c FROM drivers")->fetch_assoc()['c'];
        $passengers = $conn->query("SELECT COUNT(*) as c FROM passengers")->fetch_assoc()['c'];
        $routeRes   = $conn->query("SELECT COUNT(*) as c FROM routes");
        $routes     = $routeRes ? $routeRes->fetch_assoc()['c'] : 0;
        echo json_encode([
            'drivers'    => $drivers,
            'passengers' => $passengers,
            'routes'     => $routes
        ]);
        break;

    
    //  ADD DRIVER
    
    case 'add_driver':
        $name    = trim($_POST['name']     ?? '');
        $email   = trim($_POST['email']    ?? '');
        $phone   = trim($_POST['phone']    ?? '');
        $license = trim($_POST['license']  ?? '');
        $vehicle = trim($_POST['vehicle']  ?? '');
        $route   = trim($_POST['route']    ?? '');
        $pass    = $_POST['password']      ?? '';

        if (!$name || !$email || !$pass) {
            echo json_encode(['success' => false, 'message' => 'Name, email and password required.']);
            break;
        }
        $hashed = password_hash($pass, PASSWORD_DEFAULT);
        $stmt = $conn->prepare("INSERT INTO drivers (full_name, email, phone, license_number, vehicle_number, route, password) VALUES (?,?,?,?,?,?,?)");
        $stmt->bind_param('sssssss', $name, $email, $phone, $license, $vehicle, $route, $hashed);
        if ($stmt->execute()) {
            echo json_encode(['success' => true, 'message' => 'Driver added successfully.']);
        } else {
            $msg = $conn->errno === 1062 ? 'Email already registered.' : $conn->error;
            echo json_encode(['success' => false, 'message' => $msg]);
        }
        break;

    
    //  UPDATE DRIVER
    
    case 'update_driver':
        $id      = intval($_POST['id']      ?? 0);
        $name    = trim($_POST['name']      ?? '');
        $email   = trim($_POST['email']     ?? '');
        $phone   = trim($_POST['phone']     ?? '');
        $license = trim($_POST['license']   ?? '');
        $vehicle = trim($_POST['vehicle']   ?? '');
        $route   = trim($_POST['route']     ?? '');

        if (!$id || !$name || !$email) {
            echo json_encode(['success' => false, 'message' => 'ID, name and email required.']);
            break;
        }
        $stmt = $conn->prepare("UPDATE drivers SET full_name=?, email=?, phone=?, license_number=?, vehicle_number=?, route=? WHERE id=?");
        $stmt->bind_param('ssssssi', $name, $email, $phone, $license, $vehicle, $route, $id);
        if ($stmt->execute()) {
            echo json_encode(['success' => true, 'message' => 'Driver updated successfully.']);
        } else {
            echo json_encode(['success' => false, 'message' => $conn->error]);
        }
        break;

    
    //  DELETE DRIVER
    
    case 'delete_driver':
        $id = intval($_POST['id'] ?? 0);
        if (!$id) { echo json_encode(['success' => false, 'message' => 'Invalid ID.']); break; }
        $stmt = $conn->prepare("DELETE FROM drivers WHERE id=?");
        $stmt->bind_param('i', $id);
        if ($stmt->execute()) {
            echo json_encode(['success' => true, 'message' => 'Driver deleted.']);
        } else {
            echo json_encode(['success' => false, 'message' => $conn->error]);
        }
        break;

    
    //  ADD ROUTE (UPDATED for new structure)
    
    case 'add_route':
        $name        = trim($_POST['name']        ?? '');
        $start       = trim($_POST['start']       ?? '');
        $end         = trim($_POST['end']         ?? '');
        $stops       = trim($_POST['stops']       ?? ''); // JSON array of ALL points with is_stop flag
        $distance    = trim($_POST['distance']    ?? '0');
        $totalPoints = intval($_POST['total_points'] ?? 0);
        $stopCount   = intval($_POST['stop_count']   ?? 0);

        if (!$name || !$start || !$end) {
            echo json_encode(['success' => false, 'message' => 'Route name, start and end required.']);
            break;
        }

        // Validate that the JSON is valid
        $stopsArray = json_decode($stops, true);
        if ($stopsArray === null && $stops !== '') {
            echo json_encode(['success' => false, 'message' => 'Invalid stops data format.']);
            break;
        }

        $stmt = $conn->prepare("INSERT INTO routes (route_name, start_point, end_point, stops, distance_km, total_points, stop_count) VALUES (?,?,?,?,?,?,?)");
        $stmt->bind_param('ssssdii', $name, $start, $end, $stops, $distance, $totalPoints, $stopCount);
        
        if ($stmt->execute()) {
            echo json_encode([
                'success' => true, 
                'message' => 'Route added successfully.',
                'route_id' => $conn->insert_id
            ]);
        } else {
            echo json_encode(['success' => false, 'message' => $conn->error]);
        }
        break;

    
    //  UPDATE ROUTE (UPDATED for new structure)
    
    case 'update_route':
        $id          = intval($_POST['id']        ?? 0);
        $name        = trim($_POST['name']        ?? '');
        $start       = trim($_POST['start']       ?? '');
        $end         = trim($_POST['end']         ?? '');
        $stops       = trim($_POST['stops']       ?? ''); // JSON array of ALL points with is_stop flag
        $distance    = trim($_POST['distance']    ?? '0');
        $totalPoints = intval($_POST['total_points'] ?? 0);
        $stopCount   = intval($_POST['stop_count']   ?? 0);

        if (!$id || !$name) {
            echo json_encode(['success' => false, 'message' => 'ID and route name required.']);
            break;
        }

        // Validate JSON
        $stopsArray = json_decode($stops, true);
        if ($stopsArray === null && $stops !== '') {
            echo json_encode(['success' => false, 'message' => 'Invalid stops data format.']);
            break;
        }

        $stmt = $conn->prepare("UPDATE routes SET route_name=?, start_point=?, end_point=?, stops=?, distance_km=?, total_points=?, stop_count=? WHERE id=?");
        $stmt->bind_param('ssssdiii', $name, $start, $end, $stops, $distance, $totalPoints, $stopCount, $id);
        
        if ($stmt->execute()) {
            echo json_encode(['success' => true, 'message' => 'Route updated successfully.']);
        } else {
            echo json_encode(['success' => false, 'message' => $conn->error]);
        }
        break;



    
    //  DELETE ROUTE
    
    case 'delete_route':
        $id = intval($_POST['id'] ?? 0);
        if (!$id) { 
            echo json_encode(['success' => false, 'message' => 'Invalid ID.']); 
            break; 
        }
        
        // Optional: Check if route is assigned to any drivers before deleting
        $checkStmt = $conn->prepare("SELECT COUNT(*) as c FROM drivers WHERE route = (SELECT route_name FROM routes WHERE id = ?)");
        $checkStmt->bind_param('i', $id);
        $checkStmt->execute();
        $checkResult = $checkStmt->get_result();
        $assignedDrivers = $checkResult->fetch_assoc()['c'];
        
        if ($assignedDrivers > 0) {
            echo json_encode([
                'success' => false, 
                'message' => "Cannot delete route. It is assigned to $assignedDrivers driver(s)."
            ]);
            break;
        }
        
        $stmt = $conn->prepare("DELETE FROM routes WHERE id=?");
        $stmt->bind_param('i', $id);
        if ($stmt->execute()) {
            echo json_encode(['success' => true, 'message' => 'Route deleted.']);
        } else {
            echo json_encode(['success' => false, 'message' => $conn->error]);
        }
        break;

    default:
        echo json_encode(['success' => false, 'message' => 'Unknown action: ' . $action]);
        break;
}

$conn->close();
?>