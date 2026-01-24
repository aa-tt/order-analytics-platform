from fastapi import FastAPI, HTTPException
from pydantic import BaseModel
import asyncpg
import os
import logging
from typing import Optional
from google.cloud import pubsub_v1
import json
from datetime import datetime

# Configure logging
logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

app = FastAPI(title="Inventory Service", version="1.0.0")

# Database connection pool
DB_POOL = None

class ReserveRequest(BaseModel):
    orderId: str
    productId: str
    quantity: int
    correlationId: Optional[str] = None

class ReleaseRequest(BaseModel):
    orderId: str
    reservationId: int

class InventoryResponse(BaseModel):
    orderId: str
    productId: str
    quantity: int
    reservationId: Optional[int] = None
    status: str
    message: Optional[str] = None

@app.on_event("startup")
async def startup():
    """Initialize database connection pool on startup"""
    global DB_POOL
    try:
        DB_POOL = await asyncpg.create_pool(
            host=os.getenv("DB_HOST", "34.47.188.178"),
            port=int(os.getenv("DB_PORT", "5432")),
            database=os.getenv("DB_NAME", "orders"),
            user=os.getenv("DB_USER", "postgres"),
            password=os.getenv("DB_PASSWORD", "postgres"),
            min_size=5,
            max_size=20,
            command_timeout=10
        )
        logger.info(f"✅ Database pool created: {os.getenv('DB_HOST')}:{os.getenv('DB_PORT')}")
    except Exception as e:
        logger.error(f"❌ Failed to create database pool: {str(e)}")
        raise

@app.on_event("shutdown")
async def shutdown():
    """Close database pool on shutdown"""
    global DB_POOL
    if DB_POOL:
        await DB_POOL.close()
        logger.info("Database pool closed")

@app.post("/api/inventory/reserve", response_model=InventoryResponse)
async def reserve_inventory(request: ReserveRequest):
    """
    Reserve inventory for an order.
    Called by saga coordinator to reserve products.
    """
    logger.info(f"📦 Reserving inventory for order: {request.orderId}, product: {request.productId}, quantity: {request.quantity}")
    
    try:
        async with DB_POOL.acquire() as conn:
            async with conn.transaction():
                # Check current inventory
                row = await conn.fetchrow(
                    "SELECT quantity, reserved_quantity FROM inventory WHERE product_id = $1",
                    request.productId
                )
                
                if not row:
                    logger.warning(f"⚠️ Product not found: {request.productId}")
                    raise HTTPException(
                        status_code=404,
                        detail=f"Product {request.productId} not found"
                    )
                
                if row['quantity'] < request.quantity:
                    logger.warning(f"⚠️ Insufficient inventory: {request.productId}, available: {row['quantity']}, requested: {request.quantity}")
                    raise HTTPException(
                        status_code=400,
                        detail=f"Insufficient inventory for {request.productId}. Available: {row['quantity']}, Requested: {request.quantity}"
                    )
                
                # Update inventory
                await conn.execute(
                    """UPDATE inventory 
                       SET quantity = quantity - $1,
                           reserved_quantity = reserved_quantity + $1,
                           updated_at = CURRENT_TIMESTAMP
                       WHERE product_id = $2""",
                    request.quantity, request.productId
                )
                
                # Create reservation record (expires_at = 24 hours from now)
                import uuid
                res_id = str(uuid.uuid4())
                reservation_id = await conn.fetchval(
                    """INSERT INTO inventory_reservations 
                       (reservation_id, product_id, order_id, quantity, status, created_at, expires_at)
                       VALUES ($1, $2, $3, $4, 'RESERVED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP + INTERVAL '24 hours')
                       RETURNING id""",
                    res_id, request.productId, request.orderId, request.quantity
                )
                
                logger.info(f"✅ Inventory reserved: reservationId={reservation_id}")
                
                # Publish event to PubSub
                try:
                    publisher = pubsub_v1.PublisherClient()
                    topic_path = f"projects/{os.getenv('GCP_PROJECT_ID')}/topics/inventory-events"
                    
                    event_data = {
                        "eventType": "INVENTORY_RESERVED",
                        "orderId": request.orderId,
                        "productId": request.productId,
                        "quantity": request.quantity,
                        "reservationId": reservation_id,
                        "correlationId": request.correlationId,
                        "timestamp": datetime.utcnow().isoformat()
                    }
                    
                    future = publisher.publish(
                        topic_path,
                        data=json.dumps(event_data).encode('utf-8'),
                        eventType="INVENTORY_RESERVED",
                        orderId=request.orderId,
                        correlationId=request.correlationId or ""
                    )
                    
                    message_id = future.result(timeout=5)
                    logger.info(f"📤 Published INVENTORY_RESERVED event: {message_id}")
                    
                except Exception as e:
                    logger.error(f"⚠️ Failed to publish event (non-blocking): {str(e)}")
                
                return InventoryResponse(
                    orderId=request.orderId,
                    productId=request.productId,
                    quantity=request.quantity,
                    reservationId=reservation_id,
                    status="SUCCESS",
                    message="Inventory reserved successfully"
                )
                
    except HTTPException:
        raise
    except Exception as e:
        logger.error(f"❌ Error reserving inventory: {str(e)}")
        raise HTTPException(
            status_code=500,
            detail=f"Failed to reserve inventory: {str(e)}"
        )

@app.post("/api/inventory/release")
async def release_inventory(request: ReleaseRequest):
    """
    Release inventory reservation (compensation).
    Called by saga coordinator when order is cancelled.
    """
    logger.info(f"🔓 Releasing inventory for order: {request.orderId}, reservationId: {request.reservationId}")
    
    try:
        async with DB_POOL.acquire() as conn:
            async with conn.transaction():
                # Get reservation details
                reservation = await conn.fetchrow(
                    """SELECT product_id, quantity, status 
                       FROM inventory_reservations 
                       WHERE id = $1 AND order_id = $2""",
                    request.reservationId, request.orderId
                )
                
                if not reservation:
                    logger.warning(f"⚠️ Reservation not found: {request.reservationId}")
                    raise HTTPException(
                        status_code=404,
                        detail=f"Reservation {request.reservationId} not found"
                    )
                
                if reservation['status'] == 'RELEASED':
                    logger.info(f"ℹ️ Reservation already released: {request.reservationId}")
                    return {"status": "SUCCESS", "message": "Already released"}
                
                # Restore inventory
                await conn.execute(
                    """UPDATE inventory 
                       SET quantity = quantity + $1,
                           reserved_quantity = reserved_quantity - $1,
                           updated_at = CURRENT_TIMESTAMP
                       WHERE product_id = $2""",
                    reservation['quantity'], reservation['product_id']
                )
                
                # Update reservation status
                await conn.execute(
                    """UPDATE inventory_reservations 
                       SET status = 'RELEASED'
                       WHERE id = $1""",
                    request.reservationId
                )
                
                logger.info(f"✅ Inventory released: reservationId={request.reservationId}")
                
                return {
                    "status": "SUCCESS",
                    "message": f"Inventory released for reservation {request.reservationId}"
                }
                
    except HTTPException:
        raise
    except Exception as e:
        logger.error(f"❌ Error releasing inventory: {str(e)}")
        raise HTTPException(
            status_code=500,
            detail=f"Failed to release inventory: {str(e)}"
        )

@app.get("/health")
async def health_check():
    """Health check endpoint"""
    try:
        # Test database connection
        async with DB_POOL.acquire() as conn:
            await conn.fetchval("SELECT 1")
        
        return {
            "status": "healthy",
            "service": "inventory-service",
            "database": "connected",
            "timestamp": datetime.utcnow().isoformat()
        }
    except Exception as e:
        logger.error(f"❌ Health check failed: {str(e)}")
        raise HTTPException(
            status_code=503,
            detail=f"Service unhealthy: {str(e)}"
        )

@app.get("/")
async def root():
    """Root endpoint"""
    return {
        "service": "Inventory Service",
        "version": "1.0.0",
        "status": "running"
    }
