<?php


header('Content-Type: application/json');
header('Access-Control-Allow-Origin: *');

require_once 'db_config.php';

$action = $_GET['action'] ?? '';
$conn   = getDB();

define('DEFAULT_SPEED_KMH', 30);

switch ($action) {

    case 'get_routes':
        $result = $conn->query("SELECT id, route_name, start_point, end_point, stop_count, distance_km FROM routes ORDER BY route_name ASC");
        $rows = [];
        while ($row = $result->fetch_assoc()) $rows[] = $row;
        echo json_encode($rows);
        break;

    case 'get_route_detail':
        $id = intval($_GET['id'] ?? 0);
        if (!$id) { 
            echo json_encode(['success' => false, 'message' => 'ID required']); 
            break; 
        }
        $stmt = $conn->prepare("SELECT id, route_name, start_point, end_point, stops, distance_km, stop_count FROM routes WHERE id = ?");
        $stmt->bind_param('i', $id);
        $stmt->execute();
        $result = $stmt->get_result();
        if ($row = $result->fetch_assoc()) {
            echo json_encode(['success' => true, 'data' => $row]);
        } else {
            echo json_encode(['success' => false, 'message' => 'Route not found']);
        }
        break;

    case 'get_bus_location':
        $route = trim($_GET['route'] ?? '');
        if (!$route) { 
            echo json_encode(['online' => false]); 
            break; 
        }

        // Step 1: Find online driver on this route (updated within 30 seconds)
        $stmt = $conn->prepare("
            SELECT dl.driver_id, dl.lat, dl.lng, dl.updated_at,
                   d.full_name as driver_name
            FROM driver_locations dl
            JOIN drivers d ON d.id = dl.driver_id
            WHERE dl.route = ?
              AND dl.status = 'online'
              AND dl.updated_at >= NOW() - INTERVAL 30 SECOND
            ORDER BY dl.updated_at DESC
            LIMIT 1
        ");
        $stmt->bind_param('s', $route);
        $stmt->execute();
        $busRow = $stmt->get_result()->fetch_assoc();

        if (!$busRow) { 
            echo json_encode(['online' => false]); 
            break; 
        }

        $busLat = floatval($busRow['lat']);
        $busLng = floatval($busRow['lng']);
        $driverId = $busRow['driver_id'];

        // Calculate REAL-TIME current speed from last two location updates
        $currentSpeed = DEFAULT_SPEED_KMH;
        
        $speedStmt = $conn->prepare("
            SELECT lat, lng, updated_at 
            FROM driver_locations 
            WHERE driver_id = ? 
            ORDER BY updated_at DESC 
            LIMIT 2
        ");
        $speedStmt->bind_param('i', $driverId);
        $speedStmt->execute();
        $lastTwo = $speedStmt->get_result()->fetch_all(MYSQLI_ASSOC);
        
        if (count($lastTwo) >= 2) {
            $latest = $lastTwo[0];
            $previous = $lastTwo[1];
            
            $distKm = haversine(
                floatval($previous['lat']), floatval($previous['lng']),
                floatval($latest['lat']), floatval($latest['lng'])
            );
            $timeDiff = abs(strtotime($latest['updated_at']) - strtotime($previous['updated_at']));
            
            if ($timeDiff > 0 && $timeDiff <= 60) {
                $calculatedSpeed = ($distKm / $timeDiff) * 3600;
                if ($calculatedSpeed >= 1 && $calculatedSpeed <= 60) {
                    $currentSpeed = $calculatedSpeed;
                }
            }
        }

        // Get route stops from database
        $routeStmt = $conn->prepare("SELECT stops, route_name FROM routes WHERE route_name = ? LIMIT 1");
        $routeStmt->bind_param('s', $route);
        $routeStmt->execute();
        $routeRow = $routeStmt->get_result()->fetch_assoc();

        if (!$routeRow) { 
            echo json_encode([
                'online' => true, 
                'lat' => $busLat, 
                'lng' => $busLng, 
                'driver_name' => $busRow['driver_name'], 
                'current_speed' => round($currentSpeed, 1),
                'stops_eta' => []
            ]); 
            break; 
        }

        $allPoints = json_decode($routeRow['stops'], true) ?? [];

        // Step 4: Extract only bus stops 
        $busStops = [];
        foreach ($allPoints as $idx => $pt) {
            if (!empty($pt['is_stop'])) {
                $pt['original_index'] = $idx;
                $busStops[] = $pt;
            }
        }

        if (empty($busStops)) {
            echo json_encode([
                'online' => true, 
                'lat' => $busLat, 
                'lng' => $busLng, 
                'driver_name' => $busRow['driver_name'], 
                'current_speed' => round($currentSpeed, 1),
                'stops_eta' => []
            ]); 
            break;
        }

        // Find which stop the bus is heading toward
        
        $nearestStopIdx = 0;
        $minDist = PHP_FLOAT_MAX;
        foreach ($busStops as $i => $stop) {
            $d = haversine($busLat, $busLng, $stop['lat'], $stop['lng']);
            if ($d < $minDist) { 
                $minDist = $d; 
                $nearestStopIdx = $i; 
            }
        }
        
        if ($minDist < 0.02 && $nearestStopIdx < count($busStops) - 1) {
            $nearestStopIdx++;
        }

        //Calculate ETA 
        $stopsEta = [];
        $cumulativeMinutes = 0;
        
        for ($i = $nearestStopIdx; $i < count($busStops); $i++) {
            $stop = $busStops[$i];
            
            // Calculate distance to this stop
            if ($i == $nearestStopIdx) {
                // Distance from bus to the nearest upcoming stop
                $segmentDist = haversine($busLat, $busLng, $stop['lat'], $stop['lng']);
            } else {
                // Distance between consecutive stops
                $prev = $busStops[$i - 1];
                $segmentDist = haversine($prev['lat'], $prev['lng'], $stop['lat'], $stop['lng']);
            }
            
            
            if ($currentSpeed > 0) {
            
                $segmentMinutes = ($segmentDist / $currentSpeed) * 60;
            } else {
                $segmentMinutes = 0;
            }
            
            $cumulativeMinutes += $segmentMinutes;
            
            // Round to 1 decimal for accuracy
            $etaDisplay = max(1, ceil($cumulativeMinutes));
            
            $stopsEta[] = [
                'stop_index'    => $i,
                'stop_name'     => $stop['name'] ?? ('Stop ' . ($i + 1)),
                'eta_minutes'   => $etaDisplay,
                'distance_km'   => round($segmentDist, 2),
                'segment_minutes' => round($segmentMinutes, 1),
            ];
            
            // Debug log 
            error_log("ETA: Stop $i: {$stop['name']} | Dist: " . round($segmentDist, 2) . "km | Speed: " . round($currentSpeed, 1) . "km/h | SegMin: " . round($segmentMinutes, 1) . " | CumMin: " . round($cumulativeMinutes, 1) . " | Display: {$etaDisplay}min");
        }

        // Return response
        echo json_encode([
            'online'           => true,
            'lat'              => $busLat,
            'lng'              => $busLng,
            'driver_name'      => $busRow['driver_name'],
            'current_speed'    => round($currentSpeed, 1),
            'nearest_stop_index' => $nearestStopIdx,
            'nearest_stop_name'  => $busStops[$nearestStopIdx]['name'] ?? 'Unknown',
            'distance_to_next'   => round($minDist, 2),
            'stops_eta'        => $stopsEta,
            'next_stop'        => !empty($stopsEta) ? $stopsEta[0]['stop_name'] : '—',
            'next_stop_eta'    => !empty($stopsEta) ? $stopsEta[0]['eta_minutes'] : 0,
        ]);
        break;

    default:
        echo json_encode(['error' => 'Unknown action']);
        break;
}

//  Haversine formula 

function haversine($lat1, $lng1, $lat2, $lng2) {
    $R    = 6371; 
    $dLat = deg2rad($lat2 - $lat1);
    $dLng = deg2rad($lng2 - $lng1);
    $a    = sin($dLat/2) * sin($dLat/2)
          + cos(deg2rad($lat1)) * cos(deg2rad($lat2))
          * sin($dLng/2) * sin($dLng/2);
    $c    = 2 * atan2(sqrt($a), sqrt(1-$a));
    return $R * $c;
}

$conn->close();
?>