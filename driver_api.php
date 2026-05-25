<?php


header('Content-Type: application/json');
header('Access-Control-Allow-Origin: *');

require_once 'db_config.php';

$action = $_GET['action'] ?? $_POST['action'] ?? '';
$conn   = getDB();

switch ($action) {

    case 'get_route_by_name':
        $name = trim($_GET['name'] ?? '');
        if (!$name) { 
            echo json_encode(['success' => false, 'message' => 'Route name required']); 
            break; 
        }
        $stmt = $conn->prepare("SELECT id, route_name, start_point, end_point, stops, distance_km, stop_count FROM routes WHERE route_name = ? LIMIT 1");
        $stmt->bind_param('s', $name);
        $stmt->execute();
        $result = $stmt->get_result();
        if ($row = $result->fetch_assoc()) {
            echo json_encode(['success' => true, 'data' => $row]);
        } else {
            echo json_encode(['success' => false, 'message' => 'Route not found']);
        }
        break;

    case 'update_location':
        $driverId  = intval($_POST['driver_id']  ?? 0);
        $lat       = floatval($_POST['lat']       ?? 0);
        $lng       = floatval($_POST['lng']       ?? 0);
        $route     = trim($_POST['route']         ?? '');
        $status    = trim($_POST['status']        ?? 'online');
        $stopIndex = intval($_POST['stop_index']  ?? -1);

        if (!$driverId) { 
            echo json_encode(['success' => false, 'message' => 'Driver ID required']); 
            break; 
        }

        $stmt = $conn->prepare("
            INSERT INTO driver_locations (driver_id, lat, lng, route, status, stop_index, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, NOW())
        ");
        $stmt->bind_param('iddssi', $driverId, $lat, $lng, $route, $status, $stopIndex);
        
        if ($stmt->execute()) {
            echo json_encode(['success' => true]);
        } else {
            echo json_encode(['success' => false, 'message' => $stmt->error]);
        }
        $stmt->close();
        break;

    case 'update_status':
        $driverId = intval($_POST['driver_id'] ?? 0);
        $status   = trim($_POST['status'] ?? 'offline');
        
        if (!$driverId) { 
            echo json_encode(['success' => false, 'message' => 'Driver ID required']); 
            break; 
        }
        
        // Insert a status record 
        $stmt = $conn->prepare("
            INSERT INTO driver_locations (driver_id, status, updated_at)
            VALUES (?, ?, NOW())
        ");
        $stmt->bind_param('is', $driverId, $status);
        $stmt->execute();
        echo json_encode(['success' => true]);
        $stmt->close();
        break;

    default:
        echo json_encode(['success' => false, 'message' => 'Unknown action']);
        break;
}

$conn->close();
?>