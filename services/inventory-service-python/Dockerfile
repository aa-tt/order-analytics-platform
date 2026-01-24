FROM python:3.11-slim

WORKDIR /app

# Copy requirements first for layer caching
COPY requirements.txt .

# Install dependencies
RUN pip install --no-cache-dir -r requirements.txt

# Copy application code
COPY main.py .

# Expose port
EXPOSE 8083

# Run with uvicorn - must use $PORT environment variable
CMD uvicorn main:app --host 0.0.0.0 --port $PORT --workers 1
