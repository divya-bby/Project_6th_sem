<?php
error_reporting(E_ALL);
ini_set('display_errors', 1);

define('DB_HOST', 'localhost');
define('DB_USER', 'root');    
define('DB_PASS', '');        
define('DB_NAME', 'smart_transport');

function getDB() {
    $conn = new mysqli(DB_HOST, DB_USER, DB_PASS, DB_NAME);
    
    // Check connection
    if ($conn->connect_error) {
        error_log("Database connection failed: " . $conn->connect_error);
        return null;  // Return null instead of an array
    }
    
    $conn->set_charset('utf8');
    return $conn;
}
?>